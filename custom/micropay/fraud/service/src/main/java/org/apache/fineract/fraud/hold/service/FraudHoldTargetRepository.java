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
 * Read-only lookups on core Fineract tables for the clients, savings accounts and loans that holds are placed on.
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

    public List<Long> findActiveSavingsAccountIdsOfClient(Long clientId) {
        return jdbcTemplate.queryForList("SELECT id FROM m_savings_account WHERE client_id = ? AND status_enum = ? ORDER BY id", Long.class,
                clientId, SavingsAccountStatusType.ACTIVE.getValue());
    }

    public boolean isSavingsAccountActive(Long savingsId) {
        return exists("SELECT COUNT(*) FROM m_savings_account WHERE id = ? AND status_enum = ?", savingsId,
                SavingsAccountStatusType.ACTIVE.getValue());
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
