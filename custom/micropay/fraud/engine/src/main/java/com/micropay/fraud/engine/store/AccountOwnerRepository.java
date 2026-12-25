/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.store;

import com.micropay.fraud.engine.event.AccountType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Which client owns each account. Fineract's transaction payloads do not carry the client, so the owner is learnt once
 * (from a transfer or from the Fineract API) and kept here.
 */
@Repository
@RequiredArgsConstructor
public class AccountOwnerRepository {

    private final JdbcTemplate jdbcTemplate;

    public Optional<Long> findClientId(String tenantId, AccountType accountType, Long accountId) {
        return jdbcTemplate
                .queryForList("SELECT client_id FROM fe_account_owner WHERE tenant_id = ? AND account_type = ? AND account_id = ?",
                        Long.class, tenantId, accountType.name(), accountId)
                .stream().findFirst();
    }

    public void save(String tenantId, AccountType accountType, Long accountId, Long clientId, Instant at) {
        // The owner does not change, so a known account is left alone. Not by catching the duplicate key: PostgreSQL
        // refuses
        // the rest of the transaction after a failed insert
        jdbcTemplate.update(
                "INSERT INTO fe_account_owner (tenant_id, account_type, account_id, client_id, resolved_at) "
                        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
                tenantId, accountType.name(), accountId, clientId, Timestamp.from(at));
    }
}
