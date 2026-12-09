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

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Small values the engine keeps between runs, per tenant: for example how far it has read Fineract's risk tier changes.
 */
@Repository
@RequiredArgsConstructor
public class SyncStateRepository {

    private final JdbcTemplate jdbcTemplate;

    public Optional<String> find(String tenantId, String name) {
        return jdbcTemplate.queryForList("SELECT value FROM fe_sync_state WHERE tenant_id = ? AND name = ?", String.class, tenantId, name)
                .stream().findFirst();
    }

    public void save(String tenantId, String name, String value, Instant at) {
        final int updated = jdbcTemplate.update("UPDATE fe_sync_state SET value = ?, updated_at = ? WHERE tenant_id = ? AND name = ?",
                value, Timestamp.from(at), tenantId, name);
        if (updated == 0) {
            jdbcTemplate.update("INSERT INTO fe_sync_state (tenant_id, name, value, updated_at) VALUES (?, ?, ?, ?)", tenantId, name, value,
                    Timestamp.from(at));
        }
    }
}
