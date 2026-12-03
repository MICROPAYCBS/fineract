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
