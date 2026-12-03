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
package com.micropay.fraud.engine.privacy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the engine holds about one customer, for Fineract's erasure of a customer's personal data: whether alerts are
 * still open (which blocks the erasure) and, once the customer is erased in Fineract, the scrub of the customer's name,
 * date of birth and the analysts' notes. Alerts, scores, amounts and the listed entries' own names are kept.
 */
@Service
@RequiredArgsConstructor
public class ClientPrivacyService {

    /** The name Fineract gives an erased customer. */
    public static String erasedName(long clientId) {
        return "Erased client " + clientId;
    }

    public record ClientAlerts(long clientId, long openAlerts, long openWatchlistAlerts) {
    }

    public record ScrubResult(long clientId, int profiles, int watchlistMatches, int alertNotes, int historyNotes, int reasons,
            Instant scrubbedAt) {
    }

    private final JdbcTemplate jdbcTemplate;

    /** Open alerts (not CLOSED) of every type for the customer, and how many of them are watchlist alerts. */
    public ClientAlerts openAlerts(String tenantId, long clientId) {
        final Map<String, Object> row = jdbcTemplate
                .queryForMap("SELECT COALESCE(SUM(CASE WHEN status <> 'CLOSED' THEN 1 ELSE 0 END), 0) AS open_alerts, "
                        + "COALESCE(SUM(CASE WHEN status <> 'CLOSED' AND alert_type = 'WATCHLIST' THEN 1 ELSE 0 END), 0) AS open_watchlist "
                        + "FROM fe_alert WHERE tenant_id = ? AND client_id = ?", tenantId, clientId);
        return new ClientAlerts(clientId, ((Number) row.get("open_alerts")).longValue(), ((Number) row.get("open_watchlist")).longValue());
    }

    /**
     * Replaces the customer's name with {@link #erasedName} and clears the date of birth in the client copy and the
     * watchlist matches, clears the analysts' notes on the customer's alerts and their history, and takes the
     * customer's name out of the watchlist alerts' reasons. Can be repeated.
     */
    @Transactional
    public ScrubResult scrub(String tenantId, long clientId) {
        final String name = erasedName(clientId);
        final Instant now = Instant.now();
        final int profiles = jdbcTemplate
                .update("UPDATE fe_client_profile SET display_name = ?, full_name = ?, date_of_birth = NULL, updated_at = ? "
                        + "WHERE tenant_id = ? AND client_id = ?", name, name, Timestamp.from(now), tenantId, clientId);
        final int matches = jdbcTemplate.update("UPDATE fe_watchlist_match SET client_name = ? WHERE tenant_id = ? AND client_id = ?", name,
                tenantId, clientId);
        final int alertNotes = jdbcTemplate
                .update("UPDATE fe_alert SET note = NULL WHERE tenant_id = ? AND client_id = ? AND note IS NOT NULL", tenantId, clientId);
        final int historyNotes = jdbcTemplate.update("UPDATE fe_alert_history SET note = NULL WHERE note IS NOT NULL AND alert_id IN "
                + "(SELECT id FROM fe_alert WHERE tenant_id = ? AND client_id = ?)", tenantId, clientId);
        int reasons = 0;
        final List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT r.id, r.detail FROM fe_alert_reason r JOIN fe_alert a ON a.id = r.alert_id "
                        + "WHERE a.tenant_id = ? AND a.client_id = ? AND a.alert_type = 'WATCHLIST' AND r.detail IS NOT NULL",
                tenantId, clientId);
        for (Map<String, Object> row : rows) {
            final String detail = (String) row.get("detail");
            final String scrubbed = withoutSubjectName(detail, name);
            if (!scrubbed.equals(detail)) {
                reasons += jdbcTemplate.update("UPDATE fe_alert_reason SET detail = ? WHERE id = ?", scrubbed, row.get("id"));
            }
        }
        return new ScrubResult(clientId, profiles, matches, alertNotes, historyNotes, reasons, now);
    }

    /**
     * A watchlist reason reads {@code 'Customer Name' matches OFAC entry 123 'Listed Name' ...}: the customer's name
     * (up to the first "' matches ") is replaced. Any other text is left as it is.
     */
    static String withoutSubjectName(String detail, String replacement) {
        if (detail == null || !detail.startsWith("'")) {
            return detail;
        }
        final int end = detail.indexOf("' matches ");
        if (end < 1) {
            return detail;
        }
        return "'" + replacement + detail.substring(end);
    }
}
