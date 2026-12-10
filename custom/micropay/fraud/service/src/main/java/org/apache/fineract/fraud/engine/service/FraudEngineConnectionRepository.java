/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.EXTERNAL_SERVICE_NAME;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes the FRAUD_ENGINE rows of c_external_service_properties in the current tenant's database. The
 * upstream external service API does not know this service, so these rows are only reachable here.
 */
@Repository
@RequiredArgsConstructor
public class FraudEngineConnectionRepository {

    private static final String SERVICE_ID = "(SELECT es.id FROM c_external_service es WHERE es.name = ?)";

    private final JdbcTemplate jdbcTemplate;

    /** Property name to value; a value never set is "". */
    public Map<String, String> read() {
        final Map<String, String> values = new HashMap<>();
        jdbcTemplate.query("SELECT esp.name, esp.value FROM c_external_service_properties esp JOIN c_external_service es "
                + "ON esp.external_service_id = es.id WHERE es.name = ?", rs -> {
                    final String value = rs.getString("value");
                    values.put(rs.getString("name"), value == null ? "" : value);
                }, EXTERNAL_SERVICE_NAME);
        return values;
    }

    /**
     * Sets one property; "" or null stores NULL. The rows are created when the changelog did not run for some reason.
     */
    public void write(String name, String value) {
        final String stored = value == null || value.isEmpty() ? null : value;
        final int updated = jdbcTemplate.update(
                "UPDATE c_external_service_properties SET value = ? WHERE name = ? AND external_service_id = " + SERVICE_ID, stored, name,
                EXTERNAL_SERVICE_NAME);
        if (updated > 0) {
            return;
        }
        final List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM c_external_service WHERE name = ?", Long.class,
                EXTERNAL_SERVICE_NAME);
        if (ids.isEmpty()) {
            jdbcTemplate.update("INSERT INTO c_external_service (name) VALUES (?)", EXTERNAL_SERVICE_NAME);
        }
        jdbcTemplate.update(
                "INSERT INTO c_external_service_properties (name, value, external_service_id) VALUES (?, ?, " + SERVICE_ID + ")", name,
                stored, EXTERNAL_SERVICE_NAME);
    }
}
