/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.fraud.blacklist.service;

import com.google.gson.JsonObject;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectType;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.hold.data.FraudHoldEffectType;
import org.apache.fineract.fraud.hold.service.FraudHoldRepository;
import org.apache.fineract.fraud.hold.service.FraudHoldTargetRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.springframework.stereotype.Service;

/**
 * Keeps the savings account blocks of a blacklist entry in line with the entry, using Fineract's own debit and credit
 * blocks so every existing check on those keeps working. Withdrawals and transfers block debits, deposits block
 * credits, on all of the customer's active savings accounts. Each block the entry actually made is recorded, so lifting
 * it only reverts its own changes; a block another blacklist entry or an active fraud hold still needs is handed over
 * to that entry or hold instead of being lifted.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlacklistEffectService {

    private final BlacklistRepository blacklistRepository;
    private final FraudHoldRepository holdRepository;
    private final FraudHoldTargetRepository targetRepository;
    private final SavingsAccountWritePlatformService savingsAccountWritePlatformService;
    private final FromJsonHelper fromJsonHelper;

    /**
     * Brings the entry's account blocks up to date: lifts the ones it no longer needs (all of them when it is not in
     * force) and places the ones it needs on every active savings account of the customer, including accounts opened
     * since.
     */
    public void sync(BlacklistEntryData entry, LocalDate today) {
        final Set<BlacklistEffectType> needed = neededEffects(entry);
        final List<BlacklistEffectData> effects = blacklistRepository.findEffects(entry.getId());
        for (BlacklistEffectData effect : effects) {
            if (!needed.contains(effect.effectType())) {
                lift(effect, today);
            }
        }
        if (needed.isEmpty()) {
            return;
        }
        final String reason = "Blacklist entry " + entry.getId() + (entry.getReasonName() == null ? "" : ": " + entry.getReasonName());
        for (Long savingsId : targetRepository.findActiveSavingsAccountIdsOfClient(entry.getClientId())) {
            if (needed.contains(BlacklistEffectType.SAVINGS_DEBIT_BLOCK) && !targetRepository.areSavingsDebitsBlocked(savingsId)) {
                savingsAccountWritePlatformService.blockDebits(savingsId, reasonCommand(savingsId, reason));
                blacklistRepository.insertEffect(entry.getId(), BlacklistEffectType.SAVINGS_DEBIT_BLOCK, savingsId);
            }
            if (needed.contains(BlacklistEffectType.SAVINGS_CREDIT_BLOCK) && !targetRepository.areSavingsCreditsBlocked(savingsId)) {
                savingsAccountWritePlatformService.blockCredits(savingsId, reasonCommand(savingsId, reason));
                blacklistRepository.insertEffect(entry.getId(), BlacklistEffectType.SAVINGS_CREDIT_BLOCK, savingsId);
            }
        }
    }

    /** Lifts every block the entry made, for example when it is removed. */
    public void liftAll(Long entryId, LocalDate today) {
        for (BlacklistEffectData effect : blacklistRepository.findEffects(entryId)) {
            lift(effect, today);
        }
    }

    static Set<BlacklistEffectType> neededEffects(BlacklistEntryData entry) {
        final Set<BlacklistEffectType> needed = EnumSet.noneOf(BlacklistEffectType.class);
        if (!entry.isInForce()) {
            return needed;
        }
        if (entry.blocksDebits()) {
            needed.add(BlacklistEffectType.SAVINGS_DEBIT_BLOCK);
        }
        if (entry.blocksCredits()) {
            needed.add(BlacklistEffectType.SAVINGS_CREDIT_BLOCK);
        }
        return needed;
    }

    private void lift(BlacklistEffectData effect, LocalDate today) {
        final Long savingsId = effect.targetId();
        final Optional<Long> otherEntry = blacklistRepository.findOtherInForceEntryNeeding(effect.effectType(), savingsId,
                effect.blacklistId(), today);
        if (otherEntry.isPresent()) {
            blacklistRepository.reassignEffect(effect.id(), otherEntry.get());
            return;
        }
        if (effect.effectType() == BlacklistEffectType.SAVINGS_DEBIT_BLOCK) {
            // a fraud hold on the account or its owner keeps debits blocked: it takes the block over
            final Optional<Long> hold = holdRepository.findOtherActiveHoldCoveringSavings(savingsId, -1L);
            if (hold.isPresent()) {
                holdRepository.insertEffect(hold.get(), FraudHoldEffectType.SAVINGS_DEBIT_BLOCK, savingsId);
                blacklistRepository.deleteEffect(effect.id());
                return;
            }
        }
        if (!targetRepository.isSavingsAccountActive(savingsId)) {
            // closed or matured accounts cannot be changed and take no money anyway
            blacklistRepository.deleteEffect(effect.id());
            return;
        }
        switch (effect.effectType()) {
            case SAVINGS_DEBIT_BLOCK -> {
                if (targetRepository.areSavingsDebitsBlocked(savingsId)) {
                    savingsAccountWritePlatformService.unblockDebits(savingsId);
                } else {
                    log.info("Debits on savings account {} were already unblocked outside blacklist entry {}", savingsId,
                            effect.blacklistId());
                }
            }
            case SAVINGS_CREDIT_BLOCK -> {
                if (targetRepository.areSavingsCreditsBlocked(savingsId)) {
                    savingsAccountWritePlatformService.unblockCredits(savingsId);
                } else {
                    log.info("Credits on savings account {} were already unblocked outside blacklist entry {}", savingsId,
                            effect.blacklistId());
                }
            }
        }
        blacklistRepository.deleteEffect(effect.id());
    }

    private JsonCommand reasonCommand(Long savingsId, String reason) {
        final JsonObject json = new JsonObject();
        json.addProperty(SavingsApiConstants.reasonForBlockParamName, reason);
        return JsonCommand.fromJsonElement(savingsId, json, fromJsonHelper);
    }
}
