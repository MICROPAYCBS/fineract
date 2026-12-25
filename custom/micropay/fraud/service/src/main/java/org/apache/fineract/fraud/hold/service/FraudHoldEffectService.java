/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.service;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectType;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository;
import org.apache.fineract.fraud.hold.data.FraudHoldEffectData;
import org.apache.fineract.fraud.hold.data.FraudHoldEffectType;
import org.apache.fineract.fraud.hold.data.FraudHoldEntityType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.api.LoanApiConstants;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.springframework.stereotype.Service;

/**
 * Applies and reverts the changes a fraud hold makes to core accounts, using Fineract's own savings debit block and
 * loan fraud flag so that every existing check on those keeps working.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FraudHoldEffectService {

    /** The length of the account's own reason; the hold keeps the whole reason. */
    private static final int BLOCK_REASON_MAX_LENGTH = 256;

    private final FraudHoldRepository holdRepository;
    private final FraudHoldTargetRepository targetRepository;
    private final SavingsAccountWritePlatformService savingsAccountWritePlatformService;
    private final LoanWritePlatformService loanWritePlatformService;
    private final FromJsonHelper fromJsonHelper;
    private final BlacklistRepository blacklistRepository;

    public void applyEffects(Long holdId, FraudHoldEntityType entityType, Long entityId, String reason) {
        switch (entityType) {
            case SAVINGS_ACCOUNT -> blockSavingsDebits(holdId, entityId, reason);
            case CLIENT -> targetRepository.findOpenSavingsAccountIdsOfClient(entityId)
                    .forEach(savingsId -> blockSavingsDebits(holdId, savingsId, reason));
            case LOAN -> flagLoanAsFraud(holdId, entityId);
        }
    }

    /**
     * Reverts each change the released hold made, unless another active hold or a blacklist entry in force still needs
     * it; in that case the change is handed over so it is reverted when the last hold or entry goes.
     */
    public void revertEffects(Long holdId) {
        final List<FraudHoldEffectData> effects = holdRepository.findEffects(holdId);
        for (FraudHoldEffectData effect : effects) {
            final Optional<Long> coveringHoldId = switch (effect.effectType()) {
                case SAVINGS_DEBIT_BLOCK -> holdRepository.findOtherActiveHoldCoveringSavings(effect.targetId(), holdId);
                case LOAN_FRAUD_FLAG -> holdRepository.findOtherActiveHoldCoveringLoan(effect.targetId(), holdId);
            };
            if (coveringHoldId.isPresent()) {
                holdRepository.reassignEffect(effect.id(), coveringHoldId.get());
                continue;
            }
            if (effect.effectType() == FraudHoldEffectType.SAVINGS_DEBIT_BLOCK) {
                // a blacklist entry in force that blocks the owner's withdrawals or transfers takes the block over
                final Optional<Long> blacklistEntryId = blacklistRepository.findOtherInForceEntryNeeding(
                        BlacklistEffectType.SAVINGS_DEBIT_BLOCK, effect.targetId(), -1L, DateUtils.getBusinessLocalDate());
                if (blacklistEntryId.isPresent()) {
                    blacklistRepository.insertEffect(blacklistEntryId.get(), BlacklistEffectType.SAVINGS_DEBIT_BLOCK, effect.targetId());
                    holdRepository.deleteEffect(effect.id());
                    continue;
                }
            }
            switch (effect.effectType()) {
                case SAVINGS_DEBIT_BLOCK -> unblockSavingsDebits(effect.targetId());
                case LOAN_FRAUD_FLAG -> unflagLoan(effect.targetId());
            }
            holdRepository.deleteEffect(effect.id());
        }
    }

    private void blockSavingsDebits(Long holdId, Long savingsId, String reason) {
        if (!targetRepository.isSavingsAccountOpen(savingsId) || targetRepository.areSavingsDebitsBlocked(savingsId)) {
            // Nothing to change: accounts that are not open have no money to take and blocked ones stay blocked
            return;
        }
        final String blockReason = StringUtils.abbreviate("Fraud hold " + holdId + ": " + reason, BLOCK_REASON_MAX_LENGTH);
        if (!targetRepository.blockMaturedDebits(savingsId, blockReason)) {
            final JsonObject json = new JsonObject();
            json.addProperty(SavingsApiConstants.reasonForBlockParamName, blockReason);
            savingsAccountWritePlatformService.blockDebits(savingsId, JsonCommand.fromJsonElement(savingsId, json, fromJsonHelper));
        }
        holdRepository.insertEffect(holdId, FraudHoldEffectType.SAVINGS_DEBIT_BLOCK, savingsId);
    }

    private void unblockSavingsDebits(Long savingsId) {
        if (targetRepository.isSavingsAccountClosed(savingsId)) {
            log.info("Savings account {} has been closed since the fraud hold and stays as it is", savingsId);
            return;
        }
        if (!targetRepository.areSavingsDebitsBlocked(savingsId)) {
            log.info("Debits on savings account {} were already unblocked outside the fraud hold", savingsId);
            return;
        }
        if (!targetRepository.unblockMaturedDebits(savingsId)) {
            savingsAccountWritePlatformService.unblockDebits(savingsId);
        }
    }

    private void flagLoanAsFraud(Long holdId, Long loanId) {
        if (targetRepository.isLoanFlaggedAsFraud(loanId)) {
            return;
        }
        loanWritePlatformService.markLoanAsFraud(loanId, fraudCommand(loanId, true));
        holdRepository.insertEffect(holdId, FraudHoldEffectType.LOAN_FRAUD_FLAG, loanId);
    }

    private void unflagLoan(Long loanId) {
        if (!targetRepository.isLoanFlaggedAsFraud(loanId)) {
            log.info("Loan {} was already unflagged outside the fraud hold", loanId);
            return;
        }
        loanWritePlatformService.markLoanAsFraud(loanId, fraudCommand(loanId, false));
    }

    private JsonCommand fraudCommand(Long loanId, boolean fraud) {
        final JsonObject json = new JsonObject();
        json.addProperty(LoanApiConstants.FRAUD_ATTRIBUTE_NAME, fraud);
        return JsonCommand.fromJsonElement(loanId, json, fromJsonHelper);
    }
}
