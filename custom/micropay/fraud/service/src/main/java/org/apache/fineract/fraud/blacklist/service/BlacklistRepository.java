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
package org.apache.fineract.fraud.blacklist.service;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.blacklist.data.BlacklistCategoryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectType;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Plain JDBC storage for client blacklist entries ({@code m_client_blacklist}), their categories and the savings
 * account blocks each entry made. The tables come from the Micropay platform schema.
 */
@Repository
@RequiredArgsConstructor
public class BlacklistRepository {

    private static final String OPEN_STATUSES = "('" + BlacklistStatus.ACTIVE.name() + "', '" + BlacklistStatus.PENDING_REVIEW.name()
            + "')";
    /** In force on a date (bound twice): not removed, started and not ended. */
    static final String IN_FORCE = "b.status IN " + OPEN_STATUSES + " AND b.start_date <= ? AND (b.end_date IS NULL OR b.end_date >= ?)";

    private static final String ENTRY_SELECT = "SELECT b.*, c.display_name AS client_name, c.account_no AS client_account_no, "
            + "c.office_id AS office_id, o.name AS office_name, cv.code_value AS reason_name, cat.category_code AS category_code, "
            + "cat.description AS category_description, r.risk_name AS risk_name, s.display_name AS approved_by_name, "
            + "cu.username AS created_by_username, mu.username AS modified_by_username, "
            + "(SELECT COUNT(DISTINCT e.target_id) FROM m_client_blacklist_effect e WHERE e.blacklist_id = b.id) AS blocked_accounts "
            + "FROM m_client_blacklist b JOIN m_client c ON c.id = b.client_id LEFT JOIN m_office o ON o.id = c.office_id "
            + "LEFT JOIN m_code_value cv ON cv.id = b.blacklist_reason_id LEFT JOIN m_blacklist_category cat ON cat.id = b.blacklist_category_id "
            + "LEFT JOIN m_risk r ON r.id = b.risk_id LEFT JOIN m_staff s ON s.id = b.approvedby_id "
            + "LEFT JOIN m_appuser cu ON cu.id = b.created_by LEFT JOIN m_appuser mu ON mu.id = b.last_modified_by";

    private static final RowMapper<BlacklistEffectData> EFFECT_MAPPER = (rs, rowNum) -> new BlacklistEffectData(rs.getLong("id"),
            rs.getLong("blacklist_id"), BlacklistEffectType.valueOf(rs.getString("effect_type")), rs.getLong("target_id"));
    private static final RowMapper<BlacklistCategoryData> CATEGORY_MAPPER = (rs, rowNum) -> new BlacklistCategoryData(rs.getLong("id"),
            rs.getString("category_code"), rs.getString("description"), rs.getString("risk_level"), isYes(rs.getString("regulatory_flag")),
            isYes(rs.getString("aml_relevant")));

    private final JdbcTemplate jdbcTemplate;

    // Entries

    public Long insert(Long clientId, String customerName, BlacklistEntryValues values, LocalDate dateBlacklisted, BlacklistStatus status,
            Long approvedById, LocalDate approvalDate, Long userId, OffsetDateTime now) {
        final List<String> columns = new ArrayList<>(List.of("client_id", "customer_name", "blacklist_reason_id", "blacklist_category_id",
                "risk_id", "source_type", "reference", "date_blacklisted", "start_date", "end_date", "review_date", "status", "comments",
                "approvedby_id", "approval_date", "created_by", "created_on_utc", "last_modified_by", "last_modified_on_utc", "version"));
        final List<Object> params = new ArrayList<>();
        params.add(clientId);
        params.add(customerName);
        params.add(values.reasonId());
        params.add(values.categoryId());
        params.add(values.riskId());
        params.add(values.sourceType().name());
        params.add(values.reference());
        params.add(dateBlacklisted);
        params.add(values.startDate());
        params.add(values.endDate());
        params.add(values.reviewDate());
        params.add(status.name());
        params.add(values.comments());
        params.add(approvedById);
        params.add(approvalDate);
        params.add(userId);
        params.add(now);
        params.add(userId);
        params.add(now);
        params.add(1L);
        for (BlacklistFlag flag : BlacklistFlag.values()) {
            columns.add(flag.column());
            params.add(yesNo(values.flags().contains(flag)));
        }
        final String sql = "INSERT INTO m_client_blacklist (" + String.join(", ", columns) + ") VALUES ("
                + String.join(", ", columns.stream().map(c -> "?").toList()) + ")";
        final KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            final PreparedStatement ps = con.prepareStatement(sql, new String[] { "id" });
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            return ps;
        }, keyHolder);
        return Objects.requireNonNull(keyHolder.getKey()).longValue();
    }

    public void update(Long entryId, BlacklistEntryValues values, BlacklistStatus status, Long userId, OffsetDateTime now) {
        final StringBuilder sql = new StringBuilder("UPDATE m_client_blacklist SET blacklist_reason_id = ?, blacklist_category_id = ?, "
                + "risk_id = ?, source_type = ?, reference = ?, start_date = ?, end_date = ?, review_date = ?, status = ?, comments = ?, "
                + "last_modified_by = ?, last_modified_on_utc = ?, version = version + 1");
        final List<Object> params = new ArrayList<>();
        params.add(values.reasonId());
        params.add(values.categoryId());
        params.add(values.riskId());
        params.add(values.sourceType().name());
        params.add(values.reference());
        params.add(values.startDate());
        params.add(values.endDate());
        params.add(values.reviewDate());
        params.add(status.name());
        params.add(values.comments());
        params.add(userId);
        params.add(now);
        for (BlacklistFlag flag : BlacklistFlag.values()) {
            sql.append(", ").append(flag.column()).append(" = ?");
            params.add(yesNo(values.flags().contains(flag)));
        }
        sql.append(" WHERE id = ?");
        params.add(entryId);
        jdbcTemplate.update(sql.toString(), params.toArray());
    }

    public void updateStatus(Long entryId, BlacklistStatus status, Long userId, OffsetDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_client_blacklist SET status = ?, last_modified_by = ?, last_modified_on_utc = ?, version = version + 1 WHERE id = ?",
                status.name(), userId, now, entryId);
    }

    public Optional<BlacklistEntryData> findById(Long entryId, LocalDate today) {
        return jdbcTemplate.query(ENTRY_SELECT + " WHERE b.id = ?", mapper(today), entryId).stream().findFirst();
    }

    public List<BlacklistEntryData> findByClient(Long clientId, LocalDate today) {
        return jdbcTemplate.query(ENTRY_SELECT + " WHERE b.client_id = ? ORDER BY b.id DESC", mapper(today), clientId);
    }

    public List<BlacklistEntryData> findInForceByClient(Long clientId, LocalDate today) {
        return jdbcTemplate.query(ENTRY_SELECT + " WHERE b.client_id = ? AND " + IN_FORCE + " ORDER BY b.id DESC", mapper(today), clientId,
                today, today);
    }

    public boolean hasInForceEntryWith(Long clientId, BlacklistFlag flag, LocalDate today) {
        final Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_client_blacklist b WHERE b.client_id = ? AND b." + flag.column() + " = 'Y' AND " + IN_FORCE,
                Integer.class, clientId, today, today);
        return count != null && count > 0;
    }

    /** Filtered, newest-first page of entries across all clients, with the total number of matches. */
    public PageResult find(BlacklistFilter filter, LocalDate today) {
        final StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        final List<Object> params = new ArrayList<>();
        if (filter.status() != null) {
            where.append(" AND b.status = ?");
            params.add(filter.status().name());
        }
        if (filter.categoryId() != null) {
            where.append(" AND b.blacklist_category_id = ?");
            params.add(filter.categoryId());
        }
        if (filter.reasonId() != null) {
            where.append(" AND b.blacklist_reason_id = ?");
            params.add(filter.reasonId());
        }
        if (filter.sourceType() != null) {
            where.append(" AND b.source_type = ?");
            params.add(filter.sourceType().name());
        }
        if (filter.flag() != null) {
            where.append(" AND b.").append(filter.flag().column()).append(" = 'Y'");
        }
        if (Boolean.TRUE.equals(filter.inForce())) {
            where.append(" AND ").append(IN_FORCE);
            params.add(today);
            params.add(today);
        } else if (Boolean.FALSE.equals(filter.inForce())) {
            where.append(" AND NOT (").append(IN_FORCE).append(")");
            params.add(today);
            params.add(today);
        }
        if (Boolean.TRUE.equals(filter.reviewDue())) {
            where.append(" AND b.status IN ").append(OPEN_STATUSES).append(" AND b.review_date IS NOT NULL AND b.review_date <= ?");
            params.add(today);
        }
        if (filter.officeId() != null) {
            where.append(" AND c.office_id = ?");
            params.add(filter.officeId());
        }
        if (filter.search() != null && !filter.search().isBlank()) {
            where.append(
                    " AND (LOWER(c.display_name) LIKE ? OR LOWER(b.customer_name) LIKE ? OR c.account_no LIKE ? OR LOWER(b.reference) LIKE ?)");
            final String like = "%" + filter.search().trim().toLowerCase(Locale.ROOT) + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        final Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_client_blacklist b JOIN m_client c ON c.id = b.client_id" + where, Integer.class, params.toArray());
        final List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(filter.limit());
        pageParams.add(filter.offset());
        final List<BlacklistEntryData> items = jdbcTemplate.query(ENTRY_SELECT + where + " ORDER BY b.id DESC LIMIT ? OFFSET ?",
                mapper(today), pageParams.toArray());
        return new PageResult(total == null ? 0 : total, items);
    }

    // Nightly upkeep

    /** Open entries whose end date has passed. */
    public List<Long> findExpiredOpenEntryIds(LocalDate today) {
        return jdbcTemplate.queryForList("SELECT b.id FROM m_client_blacklist b WHERE b.status IN " + OPEN_STATUSES
                + " AND b.end_date IS NOT NULL AND b.end_date < ? ORDER BY b.id", Long.class, today);
    }

    /** Active entries whose review date has arrived. */
    public List<Long> findActiveEntryIdsDueForReview(LocalDate today) {
        return jdbcTemplate.queryForList("SELECT b.id FROM m_client_blacklist b WHERE b.status = ? AND b.review_date IS NOT NULL "
                + "AND b.review_date <= ? ORDER BY b.id", Long.class, BlacklistStatus.ACTIVE.name(), today);
    }

    /** In-force entries that block money, so their account blocks can be brought up to date. */
    public List<Long> findInForceMoneyBlockingEntryIds(LocalDate today) {
        return jdbcTemplate.queryForList("SELECT b.id FROM m_client_blacklist b WHERE " + IN_FORCE + " AND (b."
                + BlacklistFlag.BLOCK_DEPOSITS.column() + " = 'Y' OR b." + BlacklistFlag.BLOCK_WITHDRAWALS.column() + " = 'Y' OR b."
                + BlacklistFlag.BLOCK_TRANSFERS.column() + " = 'Y') ORDER BY b.id", Long.class, today, today);
    }

    /**
     * Entries that still hold account blocks although they are no longer in force (for example a future start date).
     */
    public List<Long> findNotInForceEntryIdsWithEffects(LocalDate today) {
        return jdbcTemplate.queryForList("SELECT DISTINCT b.id FROM m_client_blacklist b JOIN m_client_blacklist_effect e ON "
                + "e.blacklist_id = b.id WHERE NOT (" + IN_FORCE + ") ORDER BY b.id", Long.class, today, today);
    }

    public List<Long> findInForceMoneyBlockingEntryIdsOfClient(Long clientId, LocalDate today) {
        return jdbcTemplate.queryForList("SELECT b.id FROM m_client_blacklist b WHERE b.client_id = ? AND " + IN_FORCE + " AND (b."
                + BlacklistFlag.BLOCK_DEPOSITS.column() + " = 'Y' OR b." + BlacklistFlag.BLOCK_WITHDRAWALS.column() + " = 'Y' OR b."
                + BlacklistFlag.BLOCK_TRANSFERS.column() + " = 'Y') ORDER BY b.id", Long.class, clientId, today, today);
    }

    // Account blocks

    public void insertEffect(Long entryId, BlacklistEffectType effectType, Long savingsId) {
        jdbcTemplate.update("INSERT INTO m_client_blacklist_effect (blacklist_id, effect_type, target_id) VALUES (?, ?, ?)", entryId,
                effectType.name(), savingsId);
    }

    public List<BlacklistEffectData> findEffects(Long entryId) {
        return jdbcTemplate.query(
                "SELECT id, blacklist_id, effect_type, target_id FROM m_client_blacklist_effect WHERE blacklist_id = ? ORDER BY id",
                EFFECT_MAPPER, entryId);
    }

    public void reassignEffect(Long effectId, Long newEntryId) {
        jdbcTemplate.update("UPDATE m_client_blacklist_effect SET blacklist_id = ? WHERE id = ?", newEntryId, effectId);
    }

    public void deleteEffect(Long effectId) {
        jdbcTemplate.update("DELETE FROM m_client_blacklist_effect WHERE id = ?", effectId);
    }

    /**
     * Another in-force entry of the savings account's owner that needs the same block, so the block is handed to it
     * instead of being lifted.
     */
    public Optional<Long> findOtherInForceEntryNeeding(BlacklistEffectType effectType, Long savingsId, Long excludedEntryId,
            LocalDate today) {
        final String flagCondition = effectType == BlacklistEffectType.SAVINGS_DEBIT_BLOCK
                ? "(b." + BlacklistFlag.BLOCK_WITHDRAWALS.column() + " = 'Y' OR b." + BlacklistFlag.BLOCK_TRANSFERS.column() + " = 'Y')"
                : "b." + BlacklistFlag.BLOCK_DEPOSITS.column() + " = 'Y'";
        return jdbcTemplate.queryForList("SELECT b.id FROM m_client_blacklist b WHERE b.id <> ? AND b.client_id = "
                + "(SELECT sa.client_id FROM m_savings_account sa WHERE sa.id = ?) AND " + flagCondition + " AND " + IN_FORCE
                + " ORDER BY b.id", Long.class, excludedEntryId, savingsId, today, today).stream().findFirst();
    }

    // Categories and reference data

    public List<BlacklistCategoryData> findCategories() {
        return jdbcTemplate.query("SELECT * FROM m_blacklist_category ORDER BY category_code", CATEGORY_MAPPER);
    }

    public Optional<BlacklistCategoryData> findCategory(Long categoryId) {
        return jdbcTemplate.query("SELECT * FROM m_blacklist_category WHERE id = ?", CATEGORY_MAPPER, categoryId).stream().findFirst();
    }

    public boolean categoryCodeTaken(String categoryCode, Long excludedId) {
        final Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_blacklist_category WHERE UPPER(category_code) = ? AND id <> ?", Integer.class,
                categoryCode.toUpperCase(Locale.ROOT), excludedId == null ? -1L : excludedId);
        return count != null && count > 0;
    }

    public Long insertCategory(BlacklistCategoryData category, Long userId, OffsetDateTime now) {
        final KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            final PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO m_blacklist_category (category_code, description, risk_level, regulatory_flag, aml_relevant, created_by, "
                            + "created_on_utc, last_modified_by, last_modified_on_utc, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1)",
                    new String[] { "id" });
            ps.setString(1, category.categoryCode());
            ps.setString(2, category.description());
            ps.setString(3, category.riskLevel());
            ps.setString(4, yesNo(category.regulatory()));
            ps.setString(5, yesNo(category.amlRelevant()));
            ps.setLong(6, userId);
            ps.setObject(7, now);
            ps.setLong(8, userId);
            ps.setObject(9, now);
            return ps;
        }, keyHolder);
        return Objects.requireNonNull(keyHolder.getKey()).longValue();
    }

    public void updateCategory(BlacklistCategoryData category, Long userId, OffsetDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_blacklist_category SET category_code = ?, description = ?, risk_level = ?, regulatory_flag = ?, "
                        + "aml_relevant = ?, last_modified_by = ?, last_modified_on_utc = ?, version = version + 1 WHERE id = ?",
                category.categoryCode(), category.description(), category.riskLevel(), yesNo(category.regulatory()),
                yesNo(category.amlRelevant()), userId, now, category.id());
    }

    public boolean isBlacklistReason(Long codeValueId) {
        final Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_code_value cv JOIN m_code c ON c.id = cv.code_id " + "WHERE cv.id = ? AND c.code_name = ?",
                Integer.class, codeValueId, BlacklistConstants.REASON_CODE_NAME);
        return count != null && count > 0;
    }

    public boolean riskExists(Long riskId) {
        final Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_risk WHERE id = ?", Integer.class, riskId);
        return count != null && count > 0;
    }

    public Optional<String> findClientDisplayName(Long clientId) {
        return jdbcTemplate.queryForList("SELECT display_name FROM m_client WHERE id = ?", String.class, clientId).stream().findFirst();
    }

    /** Clients holding an identification document with this number (any type, case and surrounding spaces ignored). */
    public List<IdentifierHolder> findIdentifierHolders(String documentKey) {
        return jdbcTemplate.query("SELECT DISTINCT ci.client_id, c.display_name, c.account_no, cv.code_value AS document_type "
                + "FROM m_client_identifier ci JOIN m_client c ON c.id = ci.client_id LEFT JOIN m_code_value cv ON cv.id = ci.document_type_id "
                + "WHERE UPPER(TRIM(ci.document_key)) = ? ORDER BY ci.client_id",
                (rs, rowNum) -> new IdentifierHolder(rs.getLong("client_id"), rs.getString("display_name"), rs.getString("account_no"),
                        rs.getString("document_type")),
                documentKey.trim().toUpperCase(Locale.ROOT));
    }

    public record IdentifierHolder(Long clientId, String clientName, String accountNo, String documentType) {
    }

    public record PageResult(int totalFilteredRecords, List<BlacklistEntryData> pageItems) {
    }

    public record BlacklistFilter(BlacklistStatus status, Long categoryId, Long reasonId, BlacklistSourceType sourceType,
            BlacklistFlag flag, Boolean inForce, Boolean reviewDue, Long officeId, String search, int limit, int offset) {
    }

    private static RowMapper<BlacklistEntryData> mapper(LocalDate today) {
        return (rs, rowNum) -> mapEntry(rs, today);
    }

    private static BlacklistEntryData mapEntry(ResultSet rs, LocalDate today) throws SQLException {
        final BlacklistStatus status = BlacklistStatus.valueOf(rs.getString("status"));
        final LocalDate startDate = rs.getObject("start_date", LocalDate.class);
        final LocalDate endDate = rs.getObject("end_date", LocalDate.class);
        final LocalDate reviewDate = rs.getObject("review_date", LocalDate.class);
        return BlacklistEntryData.builder().id(rs.getLong("id")).clientId(rs.getLong("client_id")).clientName(rs.getString("client_name"))
                .clientAccountNo(rs.getString("client_account_no")).officeId(longOrNull(rs, "office_id"))
                .officeName(rs.getString("office_name")).customerName(rs.getString("customer_name"))
                .reasonId(longOrNull(rs, "blacklist_reason_id")).reasonName(rs.getString("reason_name"))
                .categoryId(longOrNull(rs, "blacklist_category_id")).categoryCode(rs.getString("category_code"))
                .categoryDescription(rs.getString("category_description")).riskId(longOrNull(rs, "risk_id"))
                .riskName(rs.getString("risk_name")).sourceType(BlacklistSourceType.valueOf(rs.getString("source_type")))
                .reference(rs.getString("reference")).dateBlacklisted(iso(rs.getObject("date_blacklisted", LocalDate.class)))
                .startDate(iso(startDate)).endDate(iso(endDate)).reviewDate(iso(reviewDate)).status(status)
                .inForce(BlacklistEntryData.isInForce(status, startDate, endDate, today))
                .reviewDue(status.isOpen() && reviewDate != null && !reviewDate.isAfter(today))
                .blockAccountOpening(isYes(rs.getString(BlacklistFlag.BLOCK_ACCOUNT_OPENING.column())))
                .blockLoanApplication(isYes(rs.getString(BlacklistFlag.BLOCK_LOAN_APPLICATION.column())))
                .blockDeposits(isYes(rs.getString(BlacklistFlag.BLOCK_DEPOSITS.column())))
                .blockWithdrawals(isYes(rs.getString(BlacklistFlag.BLOCK_WITHDRAWALS.column())))
                .blockTransfers(isYes(rs.getString(BlacklistFlag.BLOCK_TRANSFERS.column())))
                .blockDigitalChannels(isYes(rs.getString(BlacklistFlag.BLOCK_DIGITAL_CHANNELS.column())))
                .blockCardIssuance(isYes(rs.getString(BlacklistFlag.BLOCK_CARD_ISSUANCE.column())))
                .sanctionsMatch(isYes(rs.getString(BlacklistFlag.SANCTIONS_MATCH.column())))
                .pep(isYes(rs.getString(BlacklistFlag.PEP.column()))).fraud(isYes(rs.getString(BlacklistFlag.FRAUD.column())))
                .creditBureau(isYes(rs.getString(BlacklistFlag.CREDIT_BUREAU.column()))).comments(rs.getString("comments"))
                .approvedById(longOrNull(rs, "approvedby_id")).approvedByName(rs.getString("approved_by_name"))
                .approvalDate(iso(rs.getObject("approval_date", LocalDate.class))).createdByUsername(rs.getString("created_by_username"))
                .createdOn(BlacklistEntryData.iso(rs.getObject("created_on_utc", OffsetDateTime.class)))
                .lastModifiedByUsername(rs.getString("modified_by_username"))
                .lastModifiedOn(BlacklistEntryData.iso(rs.getObject("last_modified_on_utc", OffsetDateTime.class)))
                .blockedAccounts(rs.getInt("blocked_accounts")).build();
    }

    private static String iso(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static boolean isYes(String value) {
        return value != null && "Y".equalsIgnoreCase(value.trim());
    }

    static String yesNo(boolean value) {
        return value ? "Y" : "N";
    }

    /**
     * A nullable number column as Long, whatever its integer width (int4 columns refuse getObject(..., Long.class)).
     */
    private static Long longOrNull(ResultSet rs, String column) throws SQLException {
        final long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
