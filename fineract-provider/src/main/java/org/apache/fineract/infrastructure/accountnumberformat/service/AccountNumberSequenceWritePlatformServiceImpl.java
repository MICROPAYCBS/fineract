/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.service;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberSequenceRepository;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountNumberSequenceWritePlatformServiceImpl implements AccountNumberSequenceWritePlatformService {

    private final AccountNumberSequenceRepository accountNumberSequenceRepository;
    private final JdbcTemplate jdbcTemplate;
    private final DatabaseTypeResolver databaseTypeResolver;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long nextSequenceValue(final String scopeKey) {
        ensureSequenceRow(scopeKey);
        // Atomic increment in its own transaction so a rolled-back account create cannot reuse the same number.
        if (databaseTypeResolver.isPostgreSQL()) {
            final Long next = jdbcTemplate.queryForObject("""
                    UPDATE m_account_number_sequence
                       SET last_value = last_value + 1, version = version + 1
                     WHERE scope_key = ?
                    RETURNING last_value
                    """, Long.class, scopeKey);
            if (next == null) {
                throw new IllegalStateException("Account number sequence row was not inserted for " + scopeKey);
            }
            return next;
        }
        jdbcTemplate.update(
                "UPDATE m_account_number_sequence SET last_value = LAST_INSERT_ID(last_value + 1), version = version + 1 WHERE scope_key = ?",
                scopeKey);
        final Long next = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        if (next == null) {
            throw new IllegalStateException("Account number sequence row was not inserted for " + scopeKey);
        }
        return next;
    }

    private void ensureSequenceRow(final String scopeKey) {
        final String sql = databaseTypeResolver.isPostgreSQL()
                ? "INSERT INTO m_account_number_sequence (scope_key, last_value, version) VALUES (?, 0, 0) ON CONFLICT (scope_key) DO NOTHING"
                : "INSERT IGNORE INTO m_account_number_sequence (scope_key, last_value, version) VALUES (?, 0, 0)";
        jdbcTemplate.update(sql, scopeKey);
    }

    @Override
    @Transactional(readOnly = true)
    public long previewNextSequenceValue(final String scopeKey) {
        return accountNumberSequenceRepository.findByScopeKey(scopeKey).map(sequence -> sequence.getLastValue() + 1).orElse(1L);
    }
}
