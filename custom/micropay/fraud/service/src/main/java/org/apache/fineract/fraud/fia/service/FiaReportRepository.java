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
package org.apache.fineract.fraud.fia.service;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.fia.data.FiaAlertData;
import org.apache.fineract.fraud.fia.data.FiaEventData;
import org.apache.fineract.fraud.fia.data.FiaReportListItem;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.data.StoredFiaReport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes the FIA report tables. Timestamps are UTC, stored without a zone and returned as ISO strings ending
 * in Z.
 */
@Repository
@RequiredArgsConstructor
public class FiaReportRepository {

    /** Fineract's ACTIVE holiday status. */
    private static final int HOLIDAY_ACTIVE = 200;
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();

    private final JdbcTemplate jdbcTemplate;

    public record ListFilter(FiaReportType type, List<FiaReportStatus> statuses, Boolean overdue, Long clientId, String search,
            String orderBy, int offset, int limit, LocalDate today) {
    }

    public record Page(int totalFilteredRecords, List<FiaReportListItem> pageItems, Map<String, Integer> statusCounts, int overdueCount) {
    }

    /** The columns of the detail view, joined with usernames, client and office. */
    public record DetailRow(Map<String, Object> values) {

        public String string(String key) {
            final Object value = values.get(key);
            return value == null ? null : value.toString();
        }
    }

    // ---- reports

    public boolean clientExists(Long clientId) {
        final Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_client WHERE id = ?", Long.class, clientId);
        return count != null && count > 0;
    }

    /** First name, last name and email of a user, for the reporting person. */
    public Optional<String[]> userNames(Long userId) {
        return jdbcTemplate
                .query("SELECT firstname, lastname, email FROM m_appuser WHERE id = ?",
                        (rs, n) -> new String[] { rs.getString("firstname"), rs.getString("lastname"), rs.getString("email") }, userId)
                .stream().findFirst();
    }

    /** The head office (the office with no parent), whose holidays count for reports about many customers. */
    public Optional<Long> headOffice() {
        return jdbcTemplate.query("SELECT id FROM m_office WHERE parent_id IS NULL ORDER BY id", (rs, n) -> rs.getLong("id")).stream()
                .findFirst();
    }

    public Optional<Long> clientOffice(Long clientId) {
        return jdbcTemplate.query("SELECT office_id FROM m_client WHERE id = ?", (rs, n) -> rs.getLong("office_id"), clientId).stream()
                .findFirst();
    }

    /** The next reference of the type and year, e.g. STR-2026-0007. */
    public String nextReference(FiaReportType type, int year) {
        final String prefix = type.name() + "-" + year + "-";
        final List<String> references = jdbcTemplate.queryForList("SELECT reference FROM m_fia_report WHERE reference LIKE ?", String.class,
                prefix + "%");
        int max = 0;
        for (String reference : references) {
            try {
                max = Math.max(max, Integer.parseInt(reference.substring(prefix.length())));
            } catch (NumberFormatException | IndexOutOfBoundsException e) {
                // not one of ours
            }
        }
        return prefix + String.format(java.util.Locale.ROOT, "%04d", max + 1);
    }

    public Long insert(FiaReportType type, String reference, Long clientId, LocalDate suspicionFormedOn, LocalDate dueOn, String grounds,
            String actionTaken, Long userId, LocalDateTime now) {
        final KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            final PreparedStatement ps = connection.prepareStatement("INSERT INTO m_fia_report (report_type, reference, status, client_id, "
                    + "suspicion_formed_on, due_on, grounds, action_taken, version, created_by, created_on_utc, last_modified_by, "
                    + "last_modified_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?)", new String[] { "id" });
            int i = 1;
            ps.setString(i++, type.name());
            ps.setString(i++, reference);
            ps.setString(i++, FiaReportStatus.DRAFT.name());
            ps.setObject(i++, clientId);
            ps.setObject(i++, date(suspicionFormedOn));
            ps.setObject(i++, date(dueOn));
            ps.setString(i++, grounds);
            ps.setString(i++, actionTaken);
            ps.setLong(i++, userId);
            ps.setTimestamp(i++, Timestamp.valueOf(now));
            ps.setLong(i++, userId);
            ps.setTimestamp(i, Timestamp.valueOf(now));
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    public Optional<StoredFiaReport> find(Long id) {
        return jdbcTemplate.query(SELECT_STORED + " WHERE id = ?", (rs, n) -> stored(rs), id).stream().findFirst();
    }

    /** The large cash report of the period that starts on the date, if one was made. */
    public Optional<StoredFiaReport> findLctr(LocalDate periodFrom) {
        return jdbcTemplate.query(SELECT_STORED + " WHERE report_type = ? AND period_from = ? ORDER BY id", (rs, n) -> stored(rs),
                FiaReportType.LCTR.name(), Date.valueOf(periodFrom)).stream().findFirst();
    }

    /** Starts a large cash report for a period, as a DRAFT with no customer. */
    public Long insertLctr(String reference, LocalDate periodFrom, LocalDate periodTo, LocalDate dueOn, Long userId, LocalDateTime now) {
        final KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            final PreparedStatement ps = connection.prepareStatement("INSERT INTO m_fia_report (report_type, reference, status, "
                    + "period_from, period_to, due_on, version, created_by, created_on_utc, last_modified_by, last_modified_on_utc) "
                    + "VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?)", new String[] { "id" });
            int i = 1;
            ps.setString(i++, FiaReportType.LCTR.name());
            ps.setString(i++, reference);
            ps.setString(i++, FiaReportStatus.DRAFT.name());
            ps.setObject(i++, Date.valueOf(periodFrom));
            ps.setObject(i++, Date.valueOf(periodTo));
            ps.setObject(i++, date(dueOn));
            ps.setLong(i++, userId);
            ps.setTimestamp(i++, Timestamp.valueOf(now));
            ps.setLong(i++, userId);
            ps.setTimestamp(i, Timestamp.valueOf(now));
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    /** A large cash report built again: its period end and due date, and who built it. Status stays as it is. */
    public void updateLctrPeriod(Long id, LocalDate periodTo, LocalDate dueOn, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_fia_report SET period_to = ?, due_on = ?, last_modified_by = ?, last_modified_on_utc = ?, version = version + 1 "
                        + "WHERE id = ?",
                Date.valueOf(periodTo), date(dueOn), userId, Timestamp.valueOf(now), id);
    }

    /** Records a change to an editable report by the user; a REJECTED report goes back to DRAFT. */
    public void markChanged(Long id, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_fia_report SET status = ?, last_modified_by = ?, last_modified_on_utc = ?, version = version + 1 WHERE id = ?",
                FiaReportStatus.DRAFT.name(), userId, Timestamp.valueOf(now), id);
    }

    /** Excludes a line of a report (with the reason) or includes it again; false when the report has no such line. */
    public boolean setExclusion(Long reportId, String accountType, Long transactionId, boolean excluded, String reason) {
        return jdbcTemplate
                .update("UPDATE m_fia_report_transaction SET excluded = ?, exclude_reason = ? WHERE report_id = ? AND account_type = ? "
                        + "AND transaction_id = ?", excluded, excluded ? reason : null, reportId, accountType, transactionId) > 0;
    }

    private static final String SELECT_STORED = "SELECT id, report_type, reference, status, client_id, period_from, period_to, "
            + "suspicion_formed_on, due_on, grounds, action_taken, created_by, last_modified_by, sent_for_approval_by, approved_on_utc, "
            + "version FROM m_fia_report";

    private static StoredFiaReport stored(ResultSet rs) throws SQLException {
        final Timestamp approved = rs.getTimestamp("approved_on_utc");
        return new StoredFiaReport(rs.getLong("id"), FiaReportType.valueOf(rs.getString("report_type")), rs.getString("reference"),
                FiaReportStatus.valueOf(rs.getString("status")), longOrNull(rs, "client_id"), localDate(rs, "suspicion_formed_on"),
                localDate(rs, "due_on"), rs.getString("grounds"), rs.getString("action_taken"), longOrNull(rs, "created_by"),
                longOrNull(rs, "last_modified_by"), longOrNull(rs, "sent_for_approval_by"),
                approved == null ? null : approved.toLocalDateTime().toLocalDate(), rs.getInt("version"), localDate(rs, "period_from"),
                localDate(rs, "period_to"));
    }

    /** Changes the content of an editable report; a REJECTED report goes back to DRAFT. */
    public void updateContent(Long id, Long clientId, LocalDate suspicionFormedOn, LocalDate dueOn, String grounds, String actionTaken,
            Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_fia_report SET client_id = ?, suspicion_formed_on = ?, due_on = ?, grounds = ?, action_taken = ?, "
                        + "status = ?, last_modified_by = ?, last_modified_on_utc = ?, version = version + 1 WHERE id = ?",
                clientId, date(suspicionFormedOn), date(dueOn), grounds, actionTaken, FiaReportStatus.DRAFT.name(), userId,
                Timestamp.valueOf(now), id);
    }

    public void markSentForApproval(Long id, Long userId, LocalDateTime now) {
        jdbcTemplate.update(
                "UPDATE m_fia_report SET status = ?, sent_for_approval_by = ?, sent_for_approval_on_utc = ?, rejected_by = NULL, "
                        + "rejected_reason = NULL, version = version + 1 WHERE id = ?",
                FiaReportStatus.PENDING_APPROVAL.name(), userId, Timestamp.valueOf(now), id);
    }

    public void markApproved(Long id, Long userId, LocalDateTime now, String xml, String sha256) {
        jdbcTemplate.update(
                "UPDATE m_fia_report SET status = ?, approved_by = ?, approved_on_utc = ?, payload_xml = ?, payload_sha256 = ?, "
                        + "version = version + 1 WHERE id = ?",
                FiaReportStatus.APPROVED.name(), userId, Timestamp.valueOf(now), xml, sha256, id);
    }

    public void markRejected(Long id, Long userId, String reason) {
        jdbcTemplate.update("UPDATE m_fia_report SET status = ?, rejected_by = ?, rejected_reason = ?, version = version + 1 WHERE id = ?",
                FiaReportStatus.REJECTED.name(), userId, reason, id);
    }

    public void markSubmitted(Long id, String fiaReference, LocalDate submittedOn, Long userId) {
        jdbcTemplate
                .update("UPDATE m_fia_report SET status = ?, fia_reference = ?, submitted_on = ?, submitted_by = ?, version = version + 1 "
                        + "WHERE id = ?", FiaReportStatus.SUBMITTED.name(), fiaReference, date(submittedOn), userId, id);
    }

    public void delete(Long id) {
        jdbcTemplate.update("DELETE FROM m_fia_report_event WHERE report_id = ?", id);
        jdbcTemplate.update("DELETE FROM m_fia_report_alert WHERE report_id = ?", id);
        jdbcTemplate.update("DELETE FROM m_fia_report_transaction WHERE report_id = ?", id);
        jdbcTemplate.update("DELETE FROM m_fia_report WHERE id = ?", id);
    }

    public Optional<String> payload(Long id) {
        return jdbcTemplate.query("SELECT payload_xml FROM m_fia_report WHERE id = ?", (rs, n) -> rs.getString("payload_xml"), id).stream()
                .filter(java.util.Objects::nonNull).findFirst();
    }

    // ---- alerts, transactions, history

    public void replaceAlerts(Long reportId, List<FiaAlertData> alerts) {
        jdbcTemplate.update("DELETE FROM m_fia_report_alert WHERE report_id = ?", reportId);
        for (FiaAlertData alert : alerts) {
            jdbcTemplate.update("INSERT INTO m_fia_report_alert (report_id, engine_alert_id, snapshot) VALUES (?, ?, ?)", reportId,
                    alert.alertId(), alert.snapshot() == null ? null : GSON.toJson(alert.snapshot()));
        }
    }

    public List<FiaAlertData> alerts(Long reportId) {
        return jdbcTemplate.query("SELECT engine_alert_id, snapshot FROM m_fia_report_alert WHERE report_id = ? ORDER BY engine_alert_id",
                (rs, n) -> {
                    final String snapshot = rs.getString("snapshot");
                    final Map<String, Object> map = snapshot == null ? Map.of() : GSON.fromJson(snapshot, MAP_TYPE);
                    return new FiaAlertData(rs.getLong("engine_alert_id"), map);
                }, reportId);
    }

    public void replaceTransactions(Long reportId, List<FiaTransactionData> transactions) {
        jdbcTemplate.update("DELETE FROM m_fia_report_transaction WHERE report_id = ?", reportId);
        for (FiaTransactionData t : transactions) {
            jdbcTemplate.update("INSERT INTO m_fia_report_transaction (report_id, account_type, transaction_id, client_id, account_no, "
                    + "transaction_date, transaction_type, direction, amount, currency, amount_local, payment_type, receipt_number, is_cash, "
                    + "excluded, exclude_reason, lctr_basis) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", reportId,
                    t.accountType(), t.transactionId(), t.clientId(), t.accountNo(), Date.valueOf(LocalDate.parse(t.transactionDate())),
                    t.transactionType(), t.direction(), t.amount(), t.currency(), t.amountLocal(), t.paymentType(), t.receiptNumber(),
                    t.cash(), t.excluded(), t.excludeReason(), t.basis());
        }
    }

    public void updateAmountLocal(Long reportId, String accountType, Long transactionId, BigDecimal amountLocal) {
        jdbcTemplate.update(
                "UPDATE m_fia_report_transaction SET amount_local = ? WHERE report_id = ? AND account_type = ? " + "AND transaction_id = ?",
                amountLocal, reportId, accountType, transactionId);
    }

    public List<FiaTransactionData> transactions(Long reportId) {
        return jdbcTemplate.query(
                "SELECT t.account_type, t.transaction_id, t.client_id, t.account_no, t.transaction_date, t.transaction_type, "
                        + "t.direction, t.amount, t.currency, t.amount_local, t.payment_type, t.receipt_number, t.is_cash, t.excluded, "
                        + "t.exclude_reason, t.lctr_basis, c.display_name AS client_name FROM m_fia_report_transaction t "
                        + "LEFT JOIN m_client c ON c.id = t.client_id WHERE t.report_id = ? ORDER BY t.transaction_date, c.display_name, t.id",
                (rs, n) -> new FiaTransactionData(rs.getString("account_type"), rs.getLong("transaction_id"), rs.getLong("client_id"),
                        rs.getString("account_no"), localDate(rs, "transaction_date").toString(), rs.getString("transaction_type"),
                        rs.getString("direction"), rs.getBigDecimal("amount"), rs.getString("currency"), rs.getBigDecimal("amount_local"),
                        rs.getString("payment_type"), rs.getString("receipt_number"), rs.getBoolean("is_cash"), rs.getBoolean("excluded"),
                        rs.getString("exclude_reason"), rs.getString("client_name"), rs.getString("lctr_basis")),
                reportId);
    }

    public void insertEvent(Long reportId, String event, FiaReportStatus from, FiaReportStatus to, String comment, Long userId,
            LocalDateTime now) {
        jdbcTemplate.update(
                "INSERT INTO m_fia_report_event (report_id, event, from_status, to_status, comment, user_id, created_on_utc) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                reportId, event, from == null ? null : from.name(), to == null ? null : to.name(), comment, userId, Timestamp.valueOf(now));
    }

    public List<FiaEventData> events(Long reportId) {
        return jdbcTemplate.query(
                "SELECT e.id, e.event, e.from_status, e.to_status, e.comment, e.user_id, u.username, e.created_on_utc "
                        + "FROM m_fia_report_event e LEFT JOIN m_appuser u ON u.id = e.user_id WHERE e.report_id = ? ORDER BY e.id",
                (rs, n) -> new FiaEventData(rs.getLong("id"), rs.getString("event"), rs.getString("from_status"), rs.getString("to_status"),
                        rs.getString("comment"), longOrNull(rs, "user_id"), rs.getString("username"), iso(rs, "created_on_utc")),
                reportId);
    }

    /** Report ids that already include an engine alert, with their reference and status, for the alert page. */
    public List<Map<String, Object>> reportsForAlert(Long alertId) {
        return jdbcTemplate
                .queryForList("SELECT r.id, r.reference, r.status FROM m_fia_report_alert a JOIN m_fia_report r ON r.id = a.report_id "
                        + "WHERE a.engine_alert_id = ? ORDER BY r.id", alertId);
    }

    // ---- read views

    public Optional<DetailRow> detail(Long id) {
        final List<Map<String, Object>> rows = jdbcTemplate.query(SELECT_REPORT + " WHERE r.id = ?", (rs, n) -> {
            final Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getLong("id"));
            row.put("report_type", rs.getString("report_type"));
            row.put("reference", rs.getString("reference"));
            row.put("status", rs.getString("status"));
            row.put("client_id", longOrNull(rs, "client_id"));
            row.put("client_name", rs.getString("client_name"));
            row.put("client_account_no", rs.getString("client_account_no"));
            row.put("office_name", rs.getString("office_name"));
            row.put("period_from", isoDate(rs, "period_from"));
            row.put("period_to", isoDate(rs, "period_to"));
            row.put("suspicion_formed_on", isoDate(rs, "suspicion_formed_on"));
            row.put("due_on", isoDate(rs, "due_on"));
            row.put("grounds", rs.getString("grounds"));
            row.put("action_taken", rs.getString("action_taken"));
            row.put("fia_reference", rs.getString("fia_reference"));
            row.put("submitted_on", isoDate(rs, "submitted_on"));
            row.put("submitted_by_name", rs.getString("submitted_by_name"));
            row.put("created_by", longOrNull(rs, "created_by"));
            row.put("created_by_name", rs.getString("created_by_name"));
            row.put("created_on_utc", iso(rs, "created_on_utc"));
            row.put("last_modified_by", longOrNull(rs, "last_modified_by"));
            row.put("modified_by_name", rs.getString("modified_by_name"));
            row.put("last_modified_on_utc", iso(rs, "last_modified_on_utc"));
            row.put("sent_for_approval_by", longOrNull(rs, "sent_for_approval_by"));
            row.put("sent_by_name", rs.getString("sent_by_name"));
            row.put("sent_for_approval_on_utc", iso(rs, "sent_for_approval_on_utc"));
            row.put("approved_by_name", rs.getString("approved_by_name"));
            row.put("approved_on_utc", iso(rs, "approved_on_utc"));
            row.put("rejected_by_name", rs.getString("rejected_by_name"));
            row.put("rejected_reason", rs.getString("rejected_reason"));
            row.put("payload_sha256", rs.getString("payload_sha256"));
            return row;
        }, id);
        return rows.stream().findFirst().map(DetailRow::new);
    }

    public Page list(ListFilter filter) {
        final StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        final List<Object> params = new ArrayList<>();
        if (filter.type() != null) {
            where.append(" AND r.report_type = ?");
            params.add(filter.type().name());
        }
        if (filter.clientId() != null) {
            where.append(" AND r.client_id = ?");
            params.add(filter.clientId());
        }
        if (filter.search() != null && !filter.search().isBlank()) {
            final String like = "%" + filter.search().trim().toLowerCase(java.util.Locale.ROOT) + "%";
            where.append(" AND (LOWER(r.reference) LIKE ? OR LOWER(c.display_name) LIKE ? OR LOWER(c.account_no) LIKE ? "
                    + "OR LOWER(r.fia_reference) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        // counts by status ignore the status and overdue filters, so the tabs keep their numbers
        final Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (FiaReportStatus status : FiaReportStatus.values()) {
            statusCounts.put(status.name(), 0);
        }
        jdbcTemplate.query("SELECT r.status, COUNT(*) AS n FROM m_fia_report r LEFT JOIN m_client c ON c.id = r.client_id" + where
                + " GROUP BY r.status", rs -> {
                    statusCounts.put(rs.getString("status"), rs.getInt("n"));
                }, params.toArray());
        final List<Object> overdueParams = new ArrayList<>(params);
        overdueParams.add(FiaReportStatus.SUBMITTED.name());
        overdueParams.add(Date.valueOf(filter.today()));
        final Integer overdueCount = jdbcTemplate
                .queryForObject("SELECT COUNT(*) FROM m_fia_report r LEFT JOIN m_client c ON c.id = r.client_id" + where
                        + " AND r.status <> ? AND r.due_on < ?", Integer.class, overdueParams.toArray());

        if (filter.statuses() != null && !filter.statuses().isEmpty()) {
            where.append(" AND r.status IN (").append(String.join(", ", java.util.Collections.nCopies(filter.statuses().size(), "?")))
                    .append(")");
            filter.statuses().forEach(s -> params.add(s.name()));
        }
        if (filter.overdue() != null) {
            where.append(
                    filter.overdue() ? " AND r.status <> ? AND r.due_on < ?" : " AND (r.status = ? OR r.due_on IS NULL OR r.due_on >= ?)");
            params.add(FiaReportStatus.SUBMITTED.name());
            params.add(Date.valueOf(filter.today()));
        }
        final Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_fia_report r LEFT JOIN m_client c ON c.id = r.client_id" + where, Integer.class, params.toArray());
        final String order = switch (filter.orderBy() == null ? "" : filter.orderBy()) {
            case "due" -> " ORDER BY CASE WHEN r.due_on IS NULL THEN 1 ELSE 0 END, r.due_on, r.id";
            case "reference" -> " ORDER BY r.reference DESC";
            default -> " ORDER BY r.created_on_utc DESC, r.id DESC";
        };
        final List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(filter.limit());
        pageParams.add(filter.offset());
        final List<FiaReportListItem> items = jdbcTemplate.query("SELECT r.id, r.report_type, r.reference, r.status, r.client_id, "
                + "c.display_name AS client_name, c.account_no AS client_account_no, r.period_from, r.period_to, r.suspicion_formed_on, "
                + "r.due_on, r.fia_reference, r.submitted_on, cu.username AS created_by_name, r.created_on_utc, r.last_modified_on_utc, "
                + "(SELECT COUNT(*) FROM m_fia_report_alert a WHERE a.report_id = r.id) AS alert_count, "
                + "(SELECT COUNT(*) FROM m_fia_report_transaction t WHERE t.report_id = r.id) AS transaction_count "
                + "FROM m_fia_report r LEFT JOIN m_client c ON c.id = r.client_id LEFT JOIN m_appuser cu ON cu.id = r.created_by" + where
                + order + " LIMIT ? OFFSET ?", (rs, n) -> {
                    final String status = rs.getString("status");
                    final LocalDate due = localDate(rs, "due_on");
                    return new FiaReportListItem(rs.getLong("id"), rs.getString("report_type"), rs.getString("reference"), status,
                            longOrNull(rs, "client_id"), rs.getString("client_name"), rs.getString("client_account_no"),
                            isoDate(rs, "period_from"), isoDate(rs, "period_to"), isoDate(rs, "suspicion_formed_on"),
                            due == null ? null : due.toString(), isOverdue(status, due, filter.today()), rs.getString("fia_reference"),
                            isoDate(rs, "submitted_on"), rs.getString("created_by_name"), iso(rs, "created_on_utc"),
                            iso(rs, "last_modified_on_utc"), rs.getInt("alert_count"), rs.getInt("transaction_count"));
                }, pageParams.toArray());
        return new Page(total == null ? 0 : total, items, statusCounts, overdueCount == null ? 0 : overdueCount);
    }

    static boolean isOverdue(String status, LocalDate due, LocalDate today) {
        return due != null && !FiaReportStatus.SUBMITTED.name().equals(status) && due.isBefore(today);
    }

    /** Active holidays of the office that touch the period. */
    public Set<LocalDate> holidays(Long officeId, LocalDate from, LocalDate to) {
        final Set<LocalDate> days = new HashSet<>();
        jdbcTemplate.query("SELECT h.from_date, h.to_date FROM m_holiday h JOIN m_holiday_office ho ON ho.holiday_id = h.id "
                + "WHERE h.status_enum = ? AND ho.office_id = ? AND h.to_date >= ? AND h.from_date <= ?", rs -> {
                    LocalDate day = localDate(rs, "from_date");
                    final LocalDate last = localDate(rs, "to_date");
                    while (day != null && last != null && !day.isAfter(last)) {
                        days.add(day);
                        day = day.plusDays(1);
                    }
                }, HOLIDAY_ACTIVE, officeId, Date.valueOf(from), Date.valueOf(to));
        return days;
    }

    private static final String SELECT_REPORT = "SELECT r.*, c.display_name AS client_name, c.account_no AS client_account_no, "
            + "o.name AS office_name, cu.username AS created_by_name, mu.username AS modified_by_name, su.username AS sent_by_name, "
            + "au.username AS approved_by_name, ru.username AS rejected_by_name, bu.username AS submitted_by_name "
            + "FROM m_fia_report r LEFT JOIN m_client c ON c.id = r.client_id LEFT JOIN m_office o ON o.id = c.office_id "
            + "LEFT JOIN m_appuser cu ON cu.id = r.created_by LEFT JOIN m_appuser mu ON mu.id = r.last_modified_by "
            + "LEFT JOIN m_appuser su ON su.id = r.sent_for_approval_by LEFT JOIN m_appuser au ON au.id = r.approved_by "
            + "LEFT JOIN m_appuser ru ON ru.id = r.rejected_by LEFT JOIN m_appuser bu ON bu.id = r.submitted_by";

    // ---- helpers

    static BigDecimal decimal(Object value) {
        return value instanceof BigDecimal b ? b : value instanceof Number n ? new BigDecimal(n.toString()) : null;
    }

    private static Long longOrNull(ResultSet rs, String column) throws SQLException {
        final long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        final Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static String isoDate(ResultSet rs, String column) throws SQLException {
        final LocalDate value = localDate(rs, column);
        return value == null ? null : value.toString();
    }

    private static String iso(ResultSet rs, String column) throws SQLException {
        final Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime().toString() + "Z";
    }

    private static Date date(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }
}
