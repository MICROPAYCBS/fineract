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

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountSubStatusEnum;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Lookups on core Fineract tables for the clients, savings accounts and loans that holds are placed on, and the blocks
 * of matured deposits: Fineract blocks and unblocks active accounts only, but a matured deposit still has its money.
 */
@Repository
@RequiredArgsConstructor
public class FraudHoldTargetRepository {

    private final JdbcTemplate jdbcTemplate;

    public boolean clientExists(Long clientId) {
        return exists("SELECT COUNT(*) FROM m_client WHERE id = ?", clientId);
    }

    public boolean savingsAccountExists(Long savingsId) {
        return exists("SELECT COUNT(*) FROM m_savings_account WHERE id = ?", savingsId);
    }

    public boolean loanExists(Long loanId) {
        return exists("SELECT COUNT(*) FROM m_loan WHERE id = ?", loanId);
    }

    /** Accounts that can have money in them: active ones and matured deposits not paid out yet. */
    public List<Long> findOpenSavingsAccountIdsOfClient(Long clientId) {
        return jdbcTemplate.queryForList("SELECT id FROM m_savings_account WHERE client_id = ? AND status_enum IN (?, ?) ORDER BY id",
                Long.class, clientId, SavingsAccountStatusType.ACTIVE.getValue(), SavingsAccountStatusType.MATURED.getValue());
    }

    public boolean isSavingsAccountOpen(Long savingsId) {
        return exists("SELECT COUNT(*) FROM m_savings_account WHERE id = ? AND status_enum IN (?, ?)", savingsId,
                SavingsAccountStatusType.ACTIVE.getValue(), SavingsAccountStatusType.MATURED.getValue());
    }

    /**
     * Whether the account has been closed, early or not: it cannot be changed any more and takes no money. An account
     * in transfer between offices is not open either, but becomes active again.
     */
    public boolean isSavingsAccountClosed(Long savingsId) {
        return exists("SELECT COUNT(*) FROM m_savings_account WHERE id = ? AND status_enum IN (?, ?)", savingsId,
                SavingsAccountStatusType.CLOSED.getValue(), SavingsAccountStatusType.PRE_MATURE_CLOSURE.getValue());
    }

    /** Blocks the debits of a matured deposit. False when the account is not one: Fineract then blocks it. */
    public boolean blockMaturedDebits(Long savingsId, String reason) {
        return changeMatured(savingsId, SavingsAccountSubStatusEnum.BLOCK_CREDIT, SavingsAccountSubStatusEnum.BLOCK,
                SavingsAccountSubStatusEnum.BLOCK_DEBIT, reason);
    }

    public boolean blockMaturedCredits(Long savingsId, String reason) {
        return changeMatured(savingsId, SavingsAccountSubStatusEnum.BLOCK_DEBIT, SavingsAccountSubStatusEnum.BLOCK,
                SavingsAccountSubStatusEnum.BLOCK_CREDIT, reason);
    }

    /** Unblocks the debits of a matured deposit, so that it can be paid out. False when the account is not one. */
    public boolean unblockMaturedDebits(Long savingsId) {
        return changeMatured(savingsId, SavingsAccountSubStatusEnum.BLOCK, SavingsAccountSubStatusEnum.BLOCK_CREDIT,
                SavingsAccountSubStatusEnum.NONE, null);
    }

    public boolean unblockMaturedCredits(Long savingsId) {
        return changeMatured(savingsId, SavingsAccountSubStatusEnum.BLOCK, SavingsAccountSubStatusEnum.BLOCK_DEBIT,
                SavingsAccountSubStatusEnum.NONE, null);
    }

    private boolean changeMatured(Long savingsId, SavingsAccountSubStatusEnum when, SavingsAccountSubStatusEnum then,
            SavingsAccountSubStatusEnum otherwise, String reason) {
        return jdbcTemplate.update(
                "UPDATE m_savings_account SET sub_status_enum = CASE WHEN sub_status_enum = ? THEN ? ELSE ? END, reason_for_block = ?, "
                        + "version = version + 1 WHERE id = ? AND status_enum = ?",
                when.getValue(), then.getValue(), otherwise.getValue(), reason, savingsId, SavingsAccountStatusType.MATURED.getValue()) > 0;
    }

    /**
     * True when debits are already blocked, either on their own or as part of a full account block.
     */
    public boolean areSavingsDebitsBlocked(Long savingsId) {
        final Optional<Integer> subStatus = jdbcTemplate
                .queryForList("SELECT sub_status_enum FROM m_savings_account WHERE id = ?", Integer.class, savingsId).stream().findFirst();
        return subStatus.map(
                s -> s.equals(SavingsAccountSubStatusEnum.BLOCK_DEBIT.getValue()) || s.equals(SavingsAccountSubStatusEnum.BLOCK.getValue()))
                .orElse(false);
    }

    /**
     * True when credits are already blocked, either on their own or as part of a full account block.
     */
    public boolean areSavingsCreditsBlocked(Long savingsId) {
        final Optional<Integer> subStatus = jdbcTemplate
                .queryForList("SELECT sub_status_enum FROM m_savings_account WHERE id = ?", Integer.class, savingsId).stream().findFirst();
        return subStatus.map(s -> s.equals(SavingsAccountSubStatusEnum.BLOCK_CREDIT.getValue())
                || s.equals(SavingsAccountSubStatusEnum.BLOCK.getValue())).orElse(false);
    }

    public boolean isLoanFlaggedAsFraud(Long loanId) {
        return jdbcTemplate.queryForList("SELECT is_fraud FROM m_loan WHERE id = ?", Boolean.class, loanId).stream().findFirst()
                .orElse(false);
    }

    private boolean exists(String sql, Object... params) {
        final Integer count = jdbcTemplate.queryForObject(sql, Integer.class, params);
        return count != null && count > 0;
    }
}
