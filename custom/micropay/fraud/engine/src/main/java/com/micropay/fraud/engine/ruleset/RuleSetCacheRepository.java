/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.ruleset;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * The last fraud rules read from Fineract for each tenant, as Fineract sent them (/fraud/rulesets/effective), so a
 * restart while Fineract cannot be reached still scores with them.
 */
@Repository
@RequiredArgsConstructor
public class RuleSetCacheRepository {

    public record Cached(String tenantId, String payload, Instant fetchedAt) {
    }

    private final JdbcTemplate jdbcTemplate;

    public Optional<Cached> find(String tenantId) {
        return jdbcTemplate.query("SELECT tenant_id, payload, fetched_at FROM fe_rule_set_cache WHERE tenant_id = ?",
                (rs, n) -> new Cached(rs.getString("tenant_id"), rs.getString("payload"), rs.getTimestamp("fetched_at").toInstant()),
                tenantId).stream().findFirst();
    }

    public List<String> tenants() {
        return jdbcTemplate.queryForList("SELECT tenant_id FROM fe_rule_set_cache ORDER BY tenant_id", String.class);
    }

    public void save(String tenantId, String payload, Instant at) {
        final int updated = jdbcTemplate.update("UPDATE fe_rule_set_cache SET payload = ?, fetched_at = ? WHERE tenant_id = ?", payload,
                Timestamp.from(at), tenantId);
        if (updated == 0) {
            jdbcTemplate.update("INSERT INTO fe_rule_set_cache (tenant_id, payload, fetched_at) VALUES (?, ?, ?)", tenantId, payload,
                    Timestamp.from(at));
        }
    }
}
