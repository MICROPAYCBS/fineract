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
package org.apache.fineract.fraud.ruleset.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSetData;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.data.StoredFraudRuleSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Reads and writes m_fraud_rule_set. Times are UTC, stored without a zone and returned as ISO instants. */
@Repository
@RequiredArgsConstructor
public class FraudRuleSetRepository {

    private static final DateTimeFormatter ISO_SECONDS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss");

    private static final String STORED = "SELECT id, version_no, status, description, settings, effective_from_utc, created_by, "
            + "last_modified_by, submitted_by FROM m_fraud_rule_set";

    private static final String LIST = "SELECT s.*, cu.username AS created_by_name, mu.username AS modified_by_name, "
            + "su.username AS submitted_by_name, au.username AS approved_by_name, ru.username AS rejected_by_name, "
            + "xu.username AS cancelled_by_name FROM m_fraud_rule_set s LEFT JOIN m_appuser cu ON cu.id = s.created_by "
            + "LEFT JOIN m_appuser mu ON mu.id = s.last_modified_by LEFT JOIN m_appuser su ON su.id = s.submitted_by "
            + "LEFT JOIN m_appuser au ON au.id = s.approved_by LEFT JOIN m_appuser ru ON ru.id = s.rejected_by "
            + "LEFT JOIN m_appuser xu ON xu.id = s.cancelled_by";

    private final JdbcTemplate jdbcTemplate;

    public Optional<StoredFraudRuleSet> find(Long id) {
        return jdbcTemplate.query(STORED + " WHERE id = ?", (rs, n) -> stored(rs), id).stream().findFirst();
    }

    /**
     * The approved version in force at the time: the latest effective one at or before it (the higher version on a
     * tie).
     */
    public Optional<StoredFraudRuleSet> findInForce(LocalDateTime at) {
        return jdbcTemplate
                .query(STORED + " WHERE status = ? AND effective_from_utc <= ? ORDER BY effective_from_utc DESC, version_no DESC",
                        (rs, n) -> stored(rs), FraudRuleSetConstants.APPROVED, Timestamp.valueOf(at))
                .stream().findFirst();
    }

    /** The first approved version that takes effect after the time. */
    public Optional<StoredFraudRuleSet> findNextScheduled(LocalDateTime after) {
        return jdbcTemplate.query(STORED + " WHERE status = ? AND effective_from_utc > ? ORDER BY effective_from_utc, version_no DESC",
                (rs, n) -> stored(rs), FraudRuleSetConstants.APPROVED, Timestamp.valueOf(after)).stream().findFirst();
    }

    /** Newest first, with stored statuses (the read service works out SCHEDULED, ACTIVE and RETIRED). */
    public List<FraudRuleSetData> list() {
        return jdbcTemplate.query(LIST + " ORDER BY s.version_no DESC", (rs, n) -> data(rs));
    }

    public Optional<FraudRuleSetData> findData(Long id) {
        return jdbcTemplate.query(LIST + " WHERE s.id = ?", (rs, n) -> data(rs), id).stream().findFirst();
    }

    public boolean hasOpenVersion() {
        final Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_fraud_rule_set WHERE status IN (?, ?)", Integer.class,
                FraudRuleSetConstants.DRAFT, FraudRuleSetConstants.PENDING);
        return count != null && count > 0;
    }

    public int nextVersion() {
        final Integer max = jdbcTemplate.queryForObject("SELECT MAX(version_no) FROM m_fraud_rule_set", Integer.class);
        return max == null ? 1 : max + 1;
    }

    public Long insert(int versionNo, String json, String description, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "INSERT INTO m_fraud_rule_set (version_no, status, settings, description, created_by, created_on_utc, "
                        + "last_modified_by, last_modified_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                versionNo, FraudRuleSetConstants.DRAFT, json, description, userId, Timestamp.valueOf(now), userId, Timestamp.valueOf(now));
        return jdbcTemplate.queryForObject("SELECT id FROM m_fraud_rule_set WHERE version_no = ?", Long.class, versionNo);
    }

    public void update(Long id, String json, String description, Long userId, LocalDateTime now) {
        jdbcTemplate.update("UPDATE m_fraud_rule_set SET settings = ?, description = ?, last_modified_by = ?, last_modified_on_utc = ? "
                + "WHERE id = ?", json, description, userId, Timestamp.valueOf(now), id);
    }

    public void submit(Long id, Long userId, LocalDateTime now) {
        jdbcTemplate.update("UPDATE m_fraud_rule_set SET status = ?, submitted_by = ?, submitted_on_utc = ? WHERE id = ?",
                FraudRuleSetConstants.PENDING, userId, Timestamp.valueOf(now), id);
    }

    public void approve(Long id, LocalDateTime effectiveFrom, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_fraud_rule_set SET status = ?, effective_from_utc = ?, approved_by = ?, approved_on_utc = ? " + "WHERE id = ?",
                FraudRuleSetConstants.APPROVED, Timestamp.valueOf(effectiveFrom), userId, Timestamp.valueOf(now), id);
    }

    public void reject(Long id, String reason, Long userId, LocalDateTime now) {
        jdbcTemplate.update("UPDATE m_fraud_rule_set SET status = ?, reject_reason = ?, rejected_by = ?, rejected_on_utc = ? WHERE id = ?",
                FraudRuleSetConstants.DRAFT, reason, userId, Timestamp.valueOf(now), id);
    }

    public void cancel(Long id, Long userId, LocalDateTime now) {
        jdbcTemplate.update("UPDATE m_fraud_rule_set SET status = ?, cancelled_by = ?, cancelled_on_utc = ? WHERE id = ?",
                FraudRuleSetConstants.CANCELLED, userId, Timestamp.valueOf(now), id);
    }

    public void delete(Long id) {
        jdbcTemplate.update("DELETE FROM m_fraud_rule_set WHERE id = ? AND status = ?", id, FraudRuleSetConstants.DRAFT);
    }

    private static StoredFraudRuleSet stored(ResultSet rs) throws SQLException {
        final Timestamp effective = rs.getTimestamp("effective_from_utc");
        return new StoredFraudRuleSet(rs.getLong("id"), rs.getInt("version_no"), rs.getString("status"), rs.getString("description"),
                FraudRuleSettings.fromJson(rs.getString("settings")), effective == null ? null : effective.toLocalDateTime(),
                longOrNull(rs, "created_by"), longOrNull(rs, "last_modified_by"), longOrNull(rs, "submitted_by"));
    }

    private static FraudRuleSetData data(ResultSet rs) throws SQLException {
        return new FraudRuleSetData(rs.getLong("id"), rs.getInt("version_no"), rs.getString("status"), rs.getString("description"),
                FraudRuleSettings.fromJson(rs.getString("settings")).toMap(), iso(rs, "effective_from_utc"),
                rs.getString("created_by_name"), longOrNull(rs, "created_by"), iso(rs, "created_on_utc"), rs.getString("modified_by_name"),
                longOrNull(rs, "last_modified_by"), iso(rs, "last_modified_on_utc"), rs.getString("submitted_by_name"),
                longOrNull(rs, "submitted_by"), iso(rs, "submitted_on_utc"), rs.getString("approved_by_name"),
                longOrNull(rs, "approved_by"), iso(rs, "approved_on_utc"), rs.getString("rejected_by_name"), iso(rs, "rejected_on_utc"),
                rs.getString("reject_reason"), rs.getString("cancelled_by_name"), iso(rs, "cancelled_on_utc"));
    }

    private static Long longOrNull(ResultSet rs, String column) throws SQLException {
        final long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    static String iso(ResultSet rs, String column) throws SQLException {
        final Timestamp value = rs.getTimestamp(column);
        return value == null ? null : isoUtc(value.toLocalDateTime());
    }

    /** A UTC time as ISO-8601 with seconds, e.g. 2026-12-03T09:00:00Z. */
    public static String isoUtc(LocalDateTime utc) {
        return utc.truncatedTo(ChronoUnit.SECONDS).format(ISO_SECONDS) + "Z";
    }
}
