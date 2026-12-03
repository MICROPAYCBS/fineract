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
package com.micropay.fineract.privacy.erasure;

import com.micropay.fineract.privacy.service.PrivacySettings;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandProcessingResultType;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Whether a customer's personal data may be erased now, and if not, why. Checked when the erasure is requested and
 * again when it is approved.
 */
@Service
@RequiredArgsConstructor
public class ErasureBlockService {

    /** Savings and deposit accounts withdrawn, rejected, closed or closed early. */
    static final String SAVINGS_CLOSED = "400, 500, 600, 700";
    /** Loans withdrawn, rejected, closed (paid, written off or rescheduled). */
    static final String LOAN_CLOSED = "400, 500, 600, 601, 602";
    /** Share accounts rejected or closed. */
    static final String SHARE_CLOSED = "500, 600";
    static final int CLIENT_CLOSED = 600;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    /** What the checks need to know about the customer. */
    public record ClientFacts(Long id, String displayName, String accountNo, String officeName, int status, LocalDate closedOn) {

        public boolean isClosed() {
            return status == CLIENT_CLOSED;
        }
    }

    private final JdbcTemplate jdbcTemplate;
    private final PrivacySettings settings;
    private final FraudEngineClient engine;
    private final Map<String, Boolean> tables = new ConcurrentHashMap<>();

    public ClientFacts client(Long clientId) {
        final List<ClientFacts> found = jdbcTemplate.query(
                "SELECT c.id, c.display_name, c.account_no, o.name AS office_name, c.status_enum, c.closedon_date FROM m_client c "
                        + "JOIN m_office o ON o.id = c.office_id WHERE c.id = ?",
                (rs, i) -> new ClientFacts(rs.getLong("id"), rs.getString("display_name"), rs.getString("account_no"),
                        rs.getString("office_name"), rs.getInt("status_enum"), toLocalDate(rs.getDate("closedon_date"))),
                clientId);
        if (found.isEmpty()) {
            throw new ClientNotFoundException(clientId);
        }
        return found.get(0);
    }

    /** Years a closed customer's data is kept (global configuration privacy-retention-years; 10 when not set). */
    public int retentionYears() {
        final List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT value, enabled FROM c_configuration WHERE name = ?",
                ErasureConstants.RETENTION_CONFIG);
        if (rows.isEmpty() || !Boolean.TRUE.equals(rows.get(0).get("enabled")) || rows.get(0).get("value") == null) {
            return ErasureConstants.DEFAULT_RETENTION_YEARS;
        }
        return Math.max(0, ((Number) rows.get(0).get("value")).intValue());
    }

    /** The day the customer's data may be erased from, or null when the customer is not closed. */
    public static LocalDate retentionEndsOn(LocalDate closedOn, int years) {
        return closedOn == null ? null : closedOn.plusYears(years);
    }

    /**
     * Everything that stops the erasure now. With askEngine, open alerts are asked of the fraud engine (an engine that
     * cannot be reached blocks); without, the counts the engine last reported to Fineract are used.
     */
    public List<ErasureBlock> blocks(ClientFacts client, boolean askEngine) {
        final List<ErasureBlock> blocks = new ArrayList<>();
        final Long id = client.id();
        final LocalDate today = DateUtils.getBusinessLocalDate();
        if (isErased(id)) {
            blocks.add(new ErasureBlock("ERASED", "The customer's personal data has already been erased."));
            return blocks;
        }
        if (!client.isClosed()) {
            blocks.add(new ErasureBlock("NOT_CLOSED", "The customer is not closed. Close the customer first."));
        } else {
            final int years = retentionYears();
            final LocalDate endsOn = retentionEndsOn(client.closedOn(), years);
            if (endsOn == null || today.isBefore(endsOn)) {
                blocks.add(new ErasureBlock("RETENTION", retentionMessage(client.closedOn(), years, endsOn)));
            }
        }
        openAccounts(id).ifPresent(blocks::add);
        final List<String> guaranteed = jdbcTemplate.queryForList("SELECT DISTINCT l.account_no FROM m_guarantor g JOIN m_loan l "
                + "ON l.id = g.loan_id WHERE g.type_enum = 1 AND g.entity_id = ? AND g.is_active = ? AND l.loan_status_id NOT IN ("
                + LOAN_CLOSED + ") ORDER BY l.account_no", String.class, id, Boolean.TRUE);
        if (!guaranteed.isEmpty()) {
            blocks.add(new ErasureBlock("GUARANTOR", "The customer guarantees " + plural(guaranteed.size(), "loan") + " that "
                    + (guaranteed.size() == 1 ? "is" : "are") + " not closed: " + String.join(", ", guaranteed) + "."));
        }
        if (tableExists("m_fraud_hold")) {
            final Long holds = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_fraud_hold WHERE status = 'ACTIVE' AND "
                    + "((entity_type = 'CLIENT' AND entity_id = ?) OR (entity_type = 'SAVINGS_ACCOUNT' AND entity_id IN "
                    + "(SELECT id FROM m_savings_account WHERE client_id = ?)) OR (entity_type = 'LOAN' AND entity_id IN "
                    + "(SELECT id FROM m_loan WHERE client_id = ?)))", Long.class, id, id, id);
            if (holds != null && holds > 0) {
                blocks.add(new ErasureBlock("FRAUD_HOLD", "A fraud hold is in force on the customer or one of their accounts."));
            }
        }
        if (tableExists("m_client_blacklist")) {
            final Long listed = jdbcTemplate
                    .queryForObject("SELECT COUNT(*) FROM m_client_blacklist WHERE client_id = ? AND status <> 'REMOVED'", Long.class, id);
            if (listed != null && listed > 0) {
                blocks.add(new ErasureBlock("BLACKLIST", "The customer has a blacklist entry in force."));
            }
        }
        fiaReports(id, today).ifPresent(blocks::add);
        openAlerts(id, askEngine).ifPresent(blocks::add);
        final Long pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_portfolio_command_source WHERE status = ? AND "
                        + "(client_id = ? OR savings_account_id IN (SELECT id FROM m_savings_account WHERE client_id = ?) OR loan_id IN "
                        + "(SELECT id FROM m_loan WHERE client_id = ?))",
                Long.class, CommandProcessingResultType.AWAITING_APPROVAL.getValue(), id, id, id);
        if (pending != null && pending > 0) {
            blocks.add(new ErasureBlock("PENDING_APPROVALS", plural(pending.intValue(), "change") + " to the customer or their "
                    + "accounts " + (pending == 1 ? "is" : "are") + " waiting for approval. Approve or reject them first."));
        }
        final List<String> holds = jdbcTemplate.queryForList(
                "SELECT reason FROM m_privacy_legal_hold WHERE client_id = ? AND released_on_utc IS NULL ORDER BY id", String.class, id);
        if (!holds.isEmpty()) {
            blocks.add(new ErasureBlock("LEGAL_HOLD", "A legal hold is in force: " + holds.get(0)));
        }
        return blocks;
    }

    static String retentionMessage(LocalDate closedOn, int years, LocalDate endsOn) {
        if (endsOn == null) {
            return "The customer has no closure date, so the retention period cannot be worked out.";
        }
        return "The bank must keep a customer's records for " + plural(years, "year") + " after the relationship ends. The customer "
                + "was closed on " + DAY.format(closedOn) + ", so the data must be kept until " + DAY.format(endsOn) + ".";
    }

    static String plural(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }

    private Optional<ErasureBlock> openAccounts(Long id) {
        final List<String> open = new ArrayList<>();
        open.addAll(
                jdbcTemplate
                        .queryForList("SELECT account_no FROM m_savings_account WHERE client_id = ? AND status_enum NOT IN ("
                                + SAVINGS_CLOSED + ") ORDER BY id", String.class, id)
                        .stream().map(no -> "savings or deposit " + no).toList());
        open.addAll(jdbcTemplate.queryForList(
                "SELECT account_no FROM m_loan WHERE client_id = ? AND loan_status_id NOT IN (" + LOAN_CLOSED + ") ORDER BY id",
                String.class, id).stream().map(no -> "loan " + no).toList());
        open.addAll(jdbcTemplate.queryForList(
                "SELECT account_no FROM m_share_account WHERE client_id = ? AND status_enum NOT IN (" + SHARE_CLOSED + ") ORDER BY id",
                String.class, id).stream().map(no -> "shares " + no).toList());
        if (open.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ErasureBlock("OPEN_ACCOUNTS", plural(open.size(), "account") + " " + (open.size() == 1 ? "is" : "are")
                + " not closed: " + String.join(", ", open) + "."));
    }

    private Optional<ErasureBlock> fiaReports(Long id, LocalDate today) {
        if (!tableExists("m_fia_report")) {
            return Optional.empty();
        }
        final int years = settings.getFiaReportRetentionYears();
        final List<String> kept = new ArrayList<>();
        LocalDate latest = null;
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT r.reference, r.submitted_on, r.created_on_utc FROM m_fia_report r "
                + "WHERE r.client_id = ? OR EXISTS (SELECT 1 FROM m_fia_report_transaction t WHERE t.report_id = r.id AND t.client_id = ?) "
                + "ORDER BY r.id", id, id)) {
            final LocalDate submitted = toLocalDate(row.get("submitted_on"));
            final LocalDate reportDate = submitted != null ? submitted : toLocalDate(row.get("created_on_utc"));
            final LocalDate keptUntil = reportDate == null ? null : reportDate.plusYears(years);
            if (keptUntil == null || today.isBefore(keptUntil)) {
                kept.add(String.valueOf(row.get("reference")));
                if (keptUntil != null && (latest == null || keptUntil.isAfter(latest))) {
                    latest = keptUntil;
                }
            }
        }
        if (kept.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ErasureBlock("FIA_REPORT",
                (kept.size() == 1 ? "An FIA report names" : kept.size() + " FIA reports name") + " the customer (" + String.join(", ", kept)
                        + "). FIA reports and the data behind them are kept " + "for " + plural(years, "year")
                        + (latest == null ? "." : ", until " + DAY.format(latest) + ".")));
    }

    private Optional<ErasureBlock> openAlerts(Long id, boolean askEngine) {
        long open;
        if (askEngine && engine.isConfigured()) {
            try {
                open = engine.openAlerts(id).openAlerts();
            } catch (FraudEngineClient.EngineUnavailableException e) {
                return Optional.of(new ErasureBlock("OPEN_ALERTS",
                        "Could not check the customer's fraud alerts: " + e.getMessage() + " Try again later."));
            }
        } else {
            if (!tableExists("m_client_fraud_signal")) {
                return Optional.empty();
            }
            final List<Map<String, Object>> rows = jdbcTemplate
                    .queryForList("SELECT open_alerts, open_watchlist_matches FROM m_client_fraud_signal WHERE client_id = ?", id);
            open = rows.isEmpty() ? 0 : number(rows.get(0).get("open_alerts")) + number(rows.get(0).get("open_watchlist_matches"));
        }
        if (open <= 0) {
            return Optional.empty();
        }
        return Optional.of(new ErasureBlock("OPEN_ALERTS",
                plural((int) open, "fraud alert") + " on the customer " + (open == 1 ? "is" : "are") + " still open."));
    }

    private boolean isErased(Long id) {
        final Long erased = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_privacy_erasure WHERE client_id = ? AND status = ?",
                Long.class, id, ErasureConstants.STATUS_ERASED);
        return erased != null && erased > 0;
    }

    private boolean tableExists(String table) {
        return tables.computeIfAbsent(table, t -> {
            final Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_name = ?",
                    Long.class, t);
            return count != null && count > 0;
        });
    }

    private static long number(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof Date d) {
            return d.toLocalDate();
        }
        if (value instanceof java.sql.Timestamp t) {
            return t.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.time.LocalDateTime t) {
            return t.toLocalDate();
        }
        if (value instanceof java.time.OffsetDateTime t) {
            return t.toLocalDate();
        }
        return LocalDate.parse(value.toString().substring(0, 10));
    }

    /** For the queue: the blocks of many customers at once, without asking the engine. */
    public Map<Long, List<ErasureBlock>> blocksWithoutEngine(List<ClientFacts> clients) {
        final Map<Long, List<ErasureBlock>> result = new HashMap<>();
        for (ClientFacts client : clients) {
            result.put(client.id(), blocks(client, false));
        }
        return result;
    }
}
