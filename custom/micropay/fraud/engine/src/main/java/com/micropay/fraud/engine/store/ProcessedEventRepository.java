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
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Remembers which Fineract events were handled, so a redelivered Kafka record is scored once.
 */
@Repository
@RequiredArgsConstructor
public class ProcessedEventRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * @return false when the event was already processed
     */
    public boolean markProcessed(String tenantId, String eventKey, Instant at) {
        try {
            jdbcTemplate.update("INSERT INTO fe_processed_event (tenant_id, event_key, processed_at) VALUES (?, ?, ?)", tenantId, eventKey,
                    Timestamp.from(at));
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}
