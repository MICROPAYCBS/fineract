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
package org.apache.fineract.fraud.riskscore.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.riskscore.data.CountryRiskData;
import org.apache.fineract.fraud.riskscore.data.RiskClientListItem;
import org.apache.fineract.fraud.riskscore.data.RiskFactor;
import org.apache.fineract.fraud.riskscore.data.RiskHistoryData;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideData;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskSettingsData;
import org.apache.fineract.fraud.riskscore.data.RiskSignals;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.RiskTierChange;
import org.apache.fineract.fraud.riskscore.data.StoredRiskOverride;
import org.apache.fineract.fraud.riskscore.data.StoredRiskScore;
import org.apache.fineract.fraud.riskscore.data.StoredRiskSettings;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes the risk scoring tables. Timestamps are UTC, stored without a zone and returned as ISO strings
 * ending in Z.
 */
@Repository
@RequiredArgsConstructor
public class RiskScoreRepository {

    public static final String ACTIVE = "ACTIVE";
    public static final String DRAFT = "DRAFT";
    public static final String RETIRED = "RETIRED";

    /** Client statuses that are not scored: closed, rejected and withdrawn. */
    private static final String CLOSED_STATUSES = "(600, 700, 800)";
    private static final Gson GSON = new Gson();
    private static final Type FACTOR_LIST = new TypeToken<List<RiskFactor>>() {}.getType();

    private final JdbcTemplate jdbcTemplate;

    // ---- settings

    public Optional<StoredRiskSettings> findActiveSettings() {
        return jdbcTemplate
                .query("SELECT id, version_no, status, description, settings, created_by, last_modified_by FROM m_risk_score_settings"
                        + " WHERE status = ? ORDER BY version_no DESC", (rs, n) -> storedSettings(rs), ACTIVE)
                .stream().findFirst();
    }

    public Optional<StoredRiskSettings> findSettings(Long id) {
        return jdbcTemplate
                .query("SELECT id, version_no, status, description, settings, created_by, last_modified_by FROM m_risk_score_settings"
                        + " WHERE id = ?", (rs, n) -> storedSettings(rs), id)
                .stream().findFirst();
    }

    public List<RiskSettingsData> listSettings() {
        return jdbcTemplate.query(
                "SELECT s.id, s.version_no, s.status, s.description, s.settings, s.created_by, cu.username AS created_by_name, "
                        + "s.created_on_utc, s.last_modified_by, mu.username AS modified_by_name, s.last_modified_on_utc, au.username AS activated_by_name, "
                        + "s.activated_on_utc FROM m_risk_score_settings s LEFT JOIN m_appuser cu ON cu.id = s.created_by "
                        + "LEFT JOIN m_appuser mu ON mu.id = s.last_modified_by LEFT JOIN m_appuser au ON au.id = s.activated_by "
                        + "ORDER BY s.version_no DESC",
                (rs, n) -> new RiskSettingsData(rs.getLong("id"), rs.getInt("version_no"), rs.getString("status"),
                        rs.getString("description"), RiskScoreSettings.fromJson(rs.getString("settings")).toMap(),
                        rs.getString("created_by_name"), longOrNull(rs, "created_by"), iso(rs, "created_on_utc"),
                        rs.getString("modified_by_name"), longOrNull(rs, "last_modified_by"), iso(rs, "last_modified_on_utc"),
                        rs.getString("activated_by_name"), iso(rs, "activated_on_utc")));
    }

    public int nextSettingsVersion() {
        final Integer max = jdbcTemplate.queryForObject("SELECT MAX(version_no) FROM m_risk_score_settings", Integer.class);
        return max == null ? 1 : max + 1;
    }

    public boolean hasDraftSettings() {
        return count("SELECT COUNT(*) FROM m_risk_score_settings WHERE status = ?", DRAFT) > 0;
    }

    public Long insertSettings(int versionNo, String json, String description, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "INSERT INTO m_risk_score_settings (version_no, status, settings, description, created_by, created_on_utc, "
                        + "last_modified_by, last_modified_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                versionNo, DRAFT, json, description, userId, Timestamp.valueOf(now), userId, Timestamp.valueOf(now));
        return jdbcTemplate.queryForObject("SELECT id FROM m_risk_score_settings WHERE version_no = ?", Long.class, versionNo);
    }

    public void updateSettings(Long id, String json, String description, Long userId, LocalDateTime now) {
        jdbcTemplate
                .update("UPDATE m_risk_score_settings SET settings = ?, description = ?, last_modified_by = ?, last_modified_on_utc = ? "
                        + "WHERE id = ?", json, description, userId, Timestamp.valueOf(now), id);
    }

    public void activateSettings(Long id, Long userId, LocalDateTime now) {
        jdbcTemplate.update("UPDATE m_risk_score_settings SET status = ? WHERE status = ?", RETIRED, ACTIVE);
        jdbcTemplate.update("UPDATE m_risk_score_settings SET status = ?, activated_by = ?, activated_on_utc = ? WHERE id = ?", ACTIVE,
                userId, Timestamp.valueOf(now), id);
    }

    public void deleteSettings(Long id) {
        jdbcTemplate.update("DELETE FROM m_risk_score_settings WHERE id = ? AND status = ?", id, DRAFT);
    }

    private static StoredRiskSettings storedSettings(ResultSet rs) throws SQLException {
        return new StoredRiskSettings(rs.getLong("id"), rs.getInt("version_no"), rs.getString("status"), rs.getString("description"),
                RiskScoreSettings.fromJson(rs.getString("settings")), longOrNull(rs, "created_by"), longOrNull(rs, "last_modified_by"));
    }

    // ---- countries

    /** Every value of the COUNTRY code with its risk level, NONE when not listed. */
    public List<CountryRiskData> listCountries() {
        return jdbcTemplate.query("SELECT v.id, v.code_value, r.risk_level, r.source, r.list_date, r.confirmed, r.notes, u.username, "
                + "r.last_modified_on_utc FROM m_code_value v JOIN m_code c ON c.id = v.code_id "
                + "LEFT JOIN m_country_risk r ON r.country_cv_id = v.id LEFT JOIN m_appuser u ON u.id = r.last_modified_by "
                + "WHERE c.code_name = ? ORDER BY v.code_value", (rs, n) -> countryRisk(rs), RiskScoreConstants.COUNTRY_CODE);
    }

    public Optional<CountryRiskData> findCountry(Long countryId) {
        return jdbcTemplate
                .query("SELECT v.id, v.code_value, r.risk_level, r.source, r.list_date, r.confirmed, r.notes, u.username, "
                        + "r.last_modified_on_utc FROM m_code_value v JOIN m_code c ON c.id = v.code_id "
                        + "LEFT JOIN m_country_risk r ON r.country_cv_id = v.id LEFT JOIN m_appuser u ON u.id = r.last_modified_by "
                        + "WHERE c.code_name = ? AND v.id = ?", (rs, n) -> countryRisk(rs), RiskScoreConstants.COUNTRY_CODE, countryId)
                .stream().findFirst();
    }

    public void saveCountryRisk(Long countryId, String level, String source, LocalDate listDate, boolean confirmed, String notes,
            Long userId, LocalDateTime now) {
        final int updated = jdbcTemplate.update(
                "UPDATE m_country_risk SET risk_level = ?, source = ?, list_date = ?, confirmed = ?, notes = ?, "
                        + "last_modified_by = ?, last_modified_on_utc = ? WHERE country_cv_id = ?",
                level, source, date(listDate), confirmed, notes, userId, Timestamp.valueOf(now), countryId);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO m_country_risk (country_cv_id, risk_level, source, list_date, confirmed, notes, created_by, "
                            + "created_on_utc, last_modified_by, last_modified_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    countryId, level, source, date(listDate), confirmed, notes, userId, Timestamp.valueOf(now), userId,
                    Timestamp.valueOf(now));
        }
    }

    public void deleteCountryRisk(Long countryId) {
        jdbcTemplate.update("DELETE FROM m_country_risk WHERE country_cv_id = ?", countryId);
    }

    private static CountryRiskData countryRisk(ResultSet rs) throws SQLException {
        final String level = rs.getString("risk_level");
        final Date listDate = rs.getDate("list_date");
        return new CountryRiskData(rs.getLong("id"), rs.getString("code_value"), level == null ? "NONE" : level, rs.getString("source"),
                listDate == null ? null : listDate.toLocalDate().toString(), rs.getBoolean("confirmed"), rs.getString("notes"),
                rs.getString("username"), iso(rs, "last_modified_on_utc"));
    }

    // ---- scores

    public boolean clientExists(Long clientId) {
        return count("SELECT COUNT(*) FROM m_client WHERE id = ?", clientId) > 0;
    }

    public boolean clientScorable(Long clientId) {
        return count("SELECT COUNT(*) FROM m_client WHERE id = ? AND status_enum NOT IN " + CLOSED_STATUSES, clientId) > 0;
    }

    /** The next open customers after {@code afterId}, in id order. */
    public List<Long> clientIdsToScore(Long afterId, int limit) {
        return jdbcTemplate.queryForList(
                "SELECT id FROM m_client WHERE id > ? AND status_enum NOT IN " + CLOSED_STATUSES + " ORDER BY id LIMIT ?", Long.class,
                afterId, limit);
    }

    public Optional<StoredRiskScore> findScore(Long clientId) {
        return jdbcTemplate.query("SELECT * FROM m_client_risk_score WHERE client_id = ?",
                (rs, n) -> new StoredRiskScore(rs.getLong("client_id"), rs.getInt("score"), RiskTier.valueOf(rs.getString("computed_tier")),
                        RiskTier.valueOf(rs.getString("effective_tier")), rs.getBoolean("hard_trigger"), rs.getString("factors"),
                        (Integer) rs.getObject("settings_version"), rs.getString("trigger_source"), offset(rs, "calculated_on_utc"),
                        offset(rs, "tier_changed_on_utc"), localDate(rs, "first_scored_on"), localDate(rs, "last_reviewed_on"),
                        longOrNull(rs, "last_reviewed_by"), rs.getString("review_note"), localDate(rs, "next_review_date")),
                clientId).stream().findFirst();
    }

    public void saveScore(StoredRiskScore s) {
        final Object[] values = { s.score(), s.computedTier().name(), s.effectiveTier().name(), s.hardTrigger(), s.factors(),
                s.settingsVersion(), s.trigger(), utc(s.calculatedOn()), utc(s.tierChangedOn()), date(s.firstScoredOn()),
                date(s.lastReviewedOn()), s.lastReviewedBy(), s.reviewNote(), date(s.nextReviewDate()), s.clientId() };
        final int updated = jdbcTemplate
                .update("UPDATE m_client_risk_score SET score = ?, computed_tier = ?, effective_tier = ?, hard_trigger = ?, "
                        + "factors = ?, settings_version = ?, trigger_source = ?, calculated_on_utc = ?, tier_changed_on_utc = ?, first_scored_on = ?, "
                        + "last_reviewed_on = ?, last_reviewed_by = ?, review_note = ?, next_review_date = ? WHERE client_id = ?", values);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO m_client_risk_score (score, computed_tier, effective_tier, hard_trigger, factors, settings_version, "
                            + "trigger_source, calculated_on_utc, tier_changed_on_utc, first_scored_on, last_reviewed_on, last_reviewed_by, review_note, "
                            + "next_review_date, client_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    values);
        }
    }

    public void insertHistory(Long clientId, int score, RiskTier tier, String details, LocalDateTime now, Long userId) {
        jdbcTemplate.update(
                "INSERT INTO m_client_risk_score_history (client_id, calculated_score, risk_tier, contributing_factors, "
                        + "calculation_date, created_by, created_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?)",
                clientId, score, tier.name(), details, utc(now), userId, utc(now));
    }

    public List<RiskHistoryData> history(Long clientId, int limit) {
        return jdbcTemplate.query("SELECT h.id, h.calculated_score, h.risk_tier, h.contributing_factors, h.calculation_date, u.username "
                + "FROM m_client_risk_score_history h LEFT JOIN m_appuser u ON u.id = h.created_by WHERE h.client_id = ? "
                + "ORDER BY h.calculation_date DESC, h.id DESC LIMIT ?", (rs, n) -> history(rs), clientId, limit);
    }

    private static RiskHistoryData history(ResultSet rs) throws SQLException {
        String computed = null;
        String trigger = null;
        Integer version = null;
        String overrideTier = null;
        List<RiskFactor> factors = List.of();
        final String details = rs.getString("contributing_factors");
        if (details != null && details.startsWith("{")) {
            final JsonObject json = JsonParser.parseString(details).getAsJsonObject();
            computed = string(json, "computedTier");
            trigger = string(json, "trigger");
            overrideTier = string(json, "overrideTier");
            version = json.has("settingsVersion") && !json.get("settingsVersion").isJsonNull() ? json.get("settingsVersion").getAsInt()
                    : null;
            if (json.has("factors")) {
                factors = GSON.fromJson(json.get("factors"), FACTOR_LIST);
            }
        }
        return new RiskHistoryData(rs.getLong("id"), rs.getInt("calculated_score"), rs.getString("risk_tier"), computed, trigger, version,
                overrideTier, factors, isoZoned(rs, "calculation_date"), rs.getString("username"));
    }

    public List<RiskFactor> parseFactors(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return GSON.fromJson(json, FACTOR_LIST);
    }

    public String usernameOf(Long userId) {
        if (userId == null) {
            return null;
        }
        return jdbcTemplate.queryForList("SELECT username FROM m_appuser WHERE id = ?", String.class, userId).stream().findFirst()
                .orElse(null);
    }

    /** The customer's risk profile code value id, or null. */
    public Long currentProfileId(Long clientId) {
        return jdbcTemplate.queryForList("SELECT customer_risk_profile_cv_id FROM m_client WHERE id = ?", Long.class, clientId).stream()
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    /** CustomerRiskProfile code value names by id. */
    public Map<Long, String> profileValues() {
        final Map<Long, String> values = new java.util.LinkedHashMap<>();
        jdbcTemplate.query("SELECT v.id, v.code_value FROM m_code_value v JOIN m_code c ON c.id = v.code_id WHERE c.code_name = ?",
                (ResultSet rs) -> {
                    values.put(rs.getLong("id"), rs.getString("code_value"));
                }, RiskScoreConstants.CUSTOMER_RISK_PROFILE_CODE);
        return values;
    }

    public void updateProfile(Long clientId, Long codeValueId) {
        jdbcTemplate.update("UPDATE m_client SET customer_risk_profile_cv_id = ? WHERE id = ?", codeValueId, clientId);
    }

    // ---- overrides

    private static final String OVERRIDE_COLUMNS = "o.id, o.client_id, o.risk_tier, o.reason, o.expiry_date, o.status, o.requested_by, "
            + "o.requested_on_utc, o.decided_on_utc, o.decision_note, o.ended_on_utc, ru.username AS requested_by_name, "
            + "du.username AS decided_by_name, eu.username AS ended_by_name FROM m_client_risk_override o "
            + "LEFT JOIN m_appuser ru ON ru.id = o.requested_by LEFT JOIN m_appuser du ON du.id = o.decided_by "
            + "LEFT JOIN m_appuser eu ON eu.id = o.ended_by";

    public Optional<StoredRiskOverride> findOverride(Long overrideId) {
        return jdbcTemplate.query(
                "SELECT id, client_id, risk_tier, reason, expiry_date, status, requested_by FROM m_client_risk_override " + "WHERE id = ?",
                (rs, n) -> storedOverride(rs), overrideId).stream().findFirst();
    }

    public Optional<StoredRiskOverride> findOverrideByStatus(Long clientId, RiskOverrideStatus status) {
        return jdbcTemplate
                .query("SELECT id, client_id, risk_tier, reason, expiry_date, status, requested_by FROM m_client_risk_override "
                        + "WHERE client_id = ? AND status = ? ORDER BY id DESC", (rs, n) -> storedOverride(rs), clientId, status.name())
                .stream().findFirst();
    }

    public List<RiskOverrideData> listOverrides(Long clientId) {
        return jdbcTemplate.query("SELECT " + OVERRIDE_COLUMNS + " WHERE o.client_id = ? ORDER BY o.id DESC", (rs, n) -> overrideData(rs),
                clientId);
    }

    public Long insertOverride(Long clientId, RiskTier tier, String reason, LocalDate expiryDate, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "INSERT INTO m_client_risk_override (client_id, risk_tier, reason, expiry_date, status, requested_by, "
                        + "requested_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?)",
                clientId, tier.name(), reason, date(expiryDate), RiskOverrideStatus.PENDING.name(), userId, Timestamp.valueOf(now));
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM m_client_risk_override WHERE client_id = ? AND status = ?", Long.class,
                clientId, RiskOverrideStatus.PENDING.name());
    }

    public void decideOverride(Long overrideId, RiskOverrideStatus status, Long userId, String note, LocalDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_client_risk_override SET status = ?, decided_by = ?, decided_on_utc = ?, decision_note = ? WHERE id = ?",
                status.name(), userId, Timestamp.valueOf(now), note, overrideId);
    }

    public void endOverride(Long overrideId, RiskOverrideStatus status, Long userId, LocalDateTime now) {
        jdbcTemplate.update("UPDATE m_client_risk_override SET status = ?, ended_by = ?, ended_on_utc = ? WHERE id = ?", status.name(),
                userId, Timestamp.valueOf(now), overrideId);
    }

    public List<StoredRiskOverride> findExpiredOverrides(LocalDate today) {
        return jdbcTemplate.query(
                "SELECT id, client_id, risk_tier, reason, expiry_date, status, requested_by FROM m_client_risk_override "
                        + "WHERE status = ? AND expiry_date < ? ORDER BY id",
                (rs, n) -> storedOverride(rs), RiskOverrideStatus.ACTIVE.name(), date(today));
    }

    private static StoredRiskOverride storedOverride(ResultSet rs) throws SQLException {
        return new StoredRiskOverride(rs.getLong("id"), rs.getLong("client_id"), RiskTier.valueOf(rs.getString("risk_tier")),
                rs.getString("reason"), localDate(rs, "expiry_date"), RiskOverrideStatus.valueOf(rs.getString("status")),
                longOrNull(rs, "requested_by"));
    }

    private static RiskOverrideData overrideData(ResultSet rs) throws SQLException {
        final LocalDate expiry = localDate(rs, "expiry_date");
        return new RiskOverrideData(rs.getLong("id"), rs.getLong("client_id"), rs.getString("risk_tier"), rs.getString("reason"),
                expiry == null ? null : expiry.toString(), rs.getString("status"), rs.getString("requested_by_name"),
                longOrNull(rs, "requested_by"), iso(rs, "requested_on_utc"), rs.getString("decided_by_name"), iso(rs, "decided_on_utc"),
                rs.getString("decision_note"), rs.getString("ended_by_name"), iso(rs, "ended_on_utc"));
    }

    // ---- fraud engine signals

    public RiskSignals findSignals(Long clientId) {
        return jdbcTemplate.query(
                "SELECT open_alerts, confirmed_alerts, open_watchlist_matches FROM m_client_fraud_signal WHERE client_id = ?",
                (rs, n) -> new RiskSignals(rs.getInt("open_alerts"), rs.getInt("confirmed_alerts"), rs.getInt("open_watchlist_matches")),
                clientId).stream().findFirst().orElse(RiskSignals.NONE);
    }

    public void saveSignals(Long clientId, RiskSignals signals, LocalDateTime now) {
        final int updated = jdbcTemplate.update(
                "UPDATE m_client_fraud_signal SET open_alerts = ?, confirmed_alerts = ?, open_watchlist_matches = ?, "
                        + "reported_on_utc = ? WHERE client_id = ?",
                signals.openAlerts(), signals.confirmedAlerts(), signals.openWatchlistMatches(), Timestamp.valueOf(now), clientId);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO m_client_fraud_signal (client_id, open_alerts, confirmed_alerts, open_watchlist_matches, "
                            + "reported_on_utc) VALUES (?, ?, ?, ?, ?)",
                    clientId, signals.openAlerts(), signals.confirmedAlerts(), signals.openWatchlistMatches(), Timestamp.valueOf(now));
        }
    }

    // ---- lists

    public record ListFilter(List<RiskTier> tiers, Boolean reviewDue, Boolean overridden, Long officeId, String search, LocalDate today) {
    }

    public record ListPage(List<RiskClientListItem> items, long total) {
    }

    public ListPage list(ListFilter filter, String orderBy, int offset, int limit) {
        final List<Object> params = new ArrayList<>();
        final StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (filter.tiers() != null && !filter.tiers().isEmpty()) {
            where.append(" AND s.effective_tier IN (").append(String.join(", ", filter.tiers().stream().map(t -> "?").toList()))
                    .append(')');
            filter.tiers().forEach(t -> params.add(t.name()));
        }
        if (filter.reviewDue() != null) {
            where.append(
                    filter.reviewDue() ? " AND s.next_review_date <= ?" : " AND (s.next_review_date IS NULL OR s.next_review_date > ?)");
            params.add(date(filter.today()));
        }
        if (filter.overridden() != null) {
            where.append(filter.overridden() ? " AND s.effective_tier <> s.computed_tier" : " AND s.effective_tier = s.computed_tier");
        }
        if (filter.officeId() != null) {
            where.append(" AND c.office_id = ?");
            params.add(filter.officeId());
        }
        if (filter.search() != null && !filter.search().isBlank()) {
            where.append(" AND (LOWER(c.display_name) LIKE ? OR c.account_no LIKE ?)");
            final String like = "%" + filter.search().trim().toLowerCase(java.util.Locale.ROOT) + "%";
            params.add(like);
            params.add("%" + filter.search().trim() + "%");
        }
        final String from = " FROM m_client_risk_score s JOIN m_client c ON c.id = s.client_id LEFT JOIN m_office o ON o.id = c.office_id";
        final Long total = jdbcTemplate.queryForObject("SELECT COUNT(*)" + from + where, Long.class, params.toArray());
        final String order = switch (orderBy == null ? "" : orderBy) {
            case "review" -> " ORDER BY s.next_review_date ASC, s.score DESC, c.id";
            case "name" -> " ORDER BY c.display_name, c.id";
            case "calculated" -> " ORDER BY s.calculated_on_utc DESC, c.id";
            default -> " ORDER BY CASE s.effective_tier WHEN 'VERY_HIGH' THEN 4 WHEN 'HIGH' THEN 3 WHEN 'MEDIUM' THEN 2 ELSE 1 END DESC, "
                    + "s.score DESC, c.id";
        };
        params.add(limit);
        params.add(offset);
        final LocalDate today = filter.today();
        final List<RiskClientListItem> items = jdbcTemplate.query(
                "SELECT s.*, c.display_name, c.account_no, c.office_id, o.name AS office_name" + from + where + order + " LIMIT ? OFFSET ?",
                (rs, n) -> {
                    final LocalDate next = localDate(rs, "next_review_date");
                    return new RiskClientListItem(rs.getLong("client_id"), rs.getString("display_name"), rs.getString("account_no"),
                            longOrNull(rs, "office_id"), rs.getString("office_name"), rs.getInt("score"), rs.getString("computed_tier"),
                            rs.getString("effective_tier"), !rs.getString("computed_tier").equals(rs.getString("effective_tier")),
                            rs.getBoolean("hard_trigger"), next == null ? null : next.toString(), next != null && !next.isAfter(today),
                            iso(rs, "calculated_on_utc"));
                }, params.toArray());
        return new ListPage(items, total == null ? 0 : total);
    }

    /** Tier counts of the scored customers. */
    public Map<String, Long> tierCounts() {
        final Map<String, Long> counts = new java.util.LinkedHashMap<>();
        for (RiskTier tier : RiskTier.values()) {
            counts.put(tier.name(), 0L);
        }
        jdbcTemplate.query("SELECT effective_tier, COUNT(*) AS n FROM m_client_risk_score GROUP BY effective_tier", (ResultSet rs) -> {
            counts.put(rs.getString("effective_tier"), rs.getLong("n"));
        });
        return counts;
    }

    public List<RiskTierChange> tierChanges(LocalDateTime since, Long afterClientId, int limit) {
        return jdbcTemplate.query("SELECT client_id, effective_tier, tier_changed_on_utc FROM m_client_risk_score "
                + "WHERE tier_changed_on_utc > ? OR (tier_changed_on_utc = ? AND client_id > ?) ORDER BY tier_changed_on_utc, client_id LIMIT ?",
                (rs, n) -> new RiskTierChange(rs.getLong("client_id"), rs.getString("effective_tier"), iso(rs, "tier_changed_on_utc")),
                Timestamp.valueOf(since), Timestamp.valueOf(since), afterClientId == null ? 0L : afterClientId, limit);
    }

    // ---- helpers

    private long count(String sql, Object... args) {
        final Long n = jdbcTemplate.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    static Long longOrNull(ResultSet rs, String column) throws SQLException {
        final long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        final Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static java.time.OffsetDateTime offset(ResultSet rs, String column) throws SQLException {
        final Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime().atOffset(java.time.ZoneOffset.UTC);
    }

    private static String iso(ResultSet rs, String column) throws SQLException {
        final Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime().toString() + "Z";
    }

    /** A timestamp with time zone column, as an ISO instant. */
    private static String isoZoned(ResultSet rs, String column) throws SQLException {
        final java.time.OffsetDateTime value = rs.getObject(column, java.time.OffsetDateTime.class);
        return value == null ? null : value.toInstant().toString();
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
    }

    private static Date date(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    private static Timestamp utc(java.time.OffsetDateTime value) {
        return value == null ? null : Timestamp.valueOf(value.withOffsetSameInstant(java.time.ZoneOffset.UTC).toLocalDateTime());
    }

    private static Object utc(LocalDateTime value) {
        return value == null ? null : value.atOffset(java.time.ZoneOffset.UTC);
    }
}
