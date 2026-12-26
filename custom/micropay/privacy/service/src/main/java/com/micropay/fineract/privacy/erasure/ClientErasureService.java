/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.erasure;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.privacy.erasure.ErasureBlockService.ClientFacts;
import com.micropay.fineract.privacy.export.ExportFormat;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacyRequestInfo;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Erasure of closed customers' personal data once the retention period has ended. The nightly Privacy Retention job
 * lists the customers in a queue; one user requests the erasure with a reason and a different user approves it. Both
 * steps check every block again (open accounts, holds, blacklist, FIA reports, open alerts, pending approvals, legal
 * hold). Nothing is ever erased without that approval. The customer is anonymised, not deleted: accounts, transactions
 * and the general ledger stay.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClientErasureService {

    private static final Gson GSON = new Gson();

    /** No erasure request with this id. */
    public static class ErasureNotFoundException extends AbstractPlatformResourceNotFoundException {

        private static final long serialVersionUID = 1L;

        public ErasureNotFoundException(Long id) {
            super("error.msg.privacy.erasure.not.found", "Erasure request " + id + " does not exist.", id);
        }
    }

    public record RunSummary(int queued, int scrubbed, int scrubFailed) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;
    private final ErasureBlockService blockService;
    private final ClientAnonymiser anonymiser;
    private final LinkedDataEraser linkedDataEraser;
    private final FraudEngineClient engine;
    private final FromJsonHelper fromJsonHelper;

    // ---- Reading

    /** The customer's erasure status: retention, legal hold, what blocks the erasure now and the erasure history. */
    public Map<String, Object> clientStatus(Long clientId) {
        final AppUser user = context.authenticatedUser();
        user.validateHasReadPermission(ErasureConstants.ENTITY);
        accessService.requireClientInScope(user, clientId);
        final ClientFacts client = blockService.client(clientId);
        final int years = blockService.retentionYears();
        final LocalDate endsOn = ErasureBlockService.retentionEndsOn(client.closedOn(), years);
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("clientId", clientId);
        result.put("displayName", client.displayName());
        result.put("accountNo", client.accountNo());
        result.put("office", client.officeName());
        result.put("closed", client.isClosed());
        result.put("closedOnDate", client.isClosed() && client.closedOn() != null ? client.closedOn().toString() : null);
        result.put("retentionYears", years);
        result.put("retentionEndsOn", client.isClosed() && endsOn != null ? endsOn.toString() : null);
        result.put("legalHold", legalHold(clientId));
        result.put("blocks", blockService.blocks(client, true));
        result.put("fraudEngineChecked", engine.isConfigured());
        result.put("erasures", rows(ERASURE_SQL + " WHERE e.client_id = ? ORDER BY e.id DESC", clientId));
        return result;
    }

    /** The erasure queue, newest first, limited to the user's office and those below it. */
    public Map<String, Object> queue(String status, Long clientId, int offset, int limit) {
        final AppUser user = context.authenticatedUser();
        user.validateHasReadPermission(ErasureConstants.ENTITY);
        final String hierarchy = user.getOffice() == null ? "." : user.getOffice().getHierarchy();
        final StringBuilder where = new StringBuilder(" WHERE o.hierarchy LIKE ?");
        final List<Object> args = new ArrayList<>();
        args.add(hierarchy + "%");
        if (StringUtils.isNotBlank(status)) {
            final List<String> statuses = new ArrayList<>();
            for (String s : StringUtils.split(status, ',')) {
                final String value = s.trim().toUpperCase(Locale.ROOT);
                if (Set.of(ErasureConstants.STATUS_QUEUED, ErasureConstants.STATUS_REQUESTED, ErasureConstants.STATUS_ERASED,
                        ErasureConstants.STATUS_REJECTED).contains(value)) {
                    statuses.add(value);
                }
            }
            if (!statuses.isEmpty()) {
                where.append(" AND e.status IN (").append(String.join(",", statuses.stream().map(s -> "?").toList())).append(")");
                args.addAll(statuses);
            }
        }
        if (clientId != null) {
            where.append(" AND e.client_id = ?");
            args.add(clientId);
        }
        final Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_privacy_erasure e JOIN m_client c ON c.id = e.client_id "
                + "JOIN m_office o ON o.id = c.office_id" + where, Long.class, args.toArray());
        final List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        final List<Map<String, Object>> items = rows(ERASURE_SQL + where + " ORDER BY e.id DESC LIMIT ? OFFSET ?", pageArgs.toArray());
        for (Map<String, Object> item : items) {
            final String itemStatus = String.valueOf(item.get("status"));
            if (ErasureConstants.STATUS_QUEUED.equals(itemStatus) || ErasureConstants.STATUS_REQUESTED.equals(itemStatus)) {
                final Long id = ((Number) item.get("clientId")).longValue();
                item.put("blocks", blockService.blocks(blockService.client(id), false));
                item.put("legalHold", legalHold(id));
            }
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total == null ? 0 : total);
        result.put("items", items);
        result.put("retentionYears", blockService.retentionYears());
        return result;
    }

    public Map<String, Object> erasure(Long erasureId) {
        final AppUser user = context.authenticatedUser();
        user.validateHasReadPermission(ErasureConstants.ENTITY);
        final Map<String, Object> row = find(erasureId);
        accessService.requireClientInScope(user, ((Number) row.get("clientId")).longValue());
        return row;
    }

    /** The client of an erasure request (for the audit record). */
    public Long clientOf(Long erasureId) {
        final List<Long> ids = jdbcTemplate.queryForList("SELECT client_id FROM m_privacy_erasure WHERE id = ?", Long.class, erasureId);
        if (ids.isEmpty()) {
            throw new ErasureNotFoundException(erasureId);
        }
        return ids.get(0);
    }

    // ---- Commands

    @Transactional
    public CommandProcessingResult request(Long clientId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String reason = text(command.json(), "request", Set.of(ErasureConstants.REASON_PARAM), ErasureConstants.REASON_PARAM, true);
        accessService.requireClientInScope(user, clientId);
        final ClientFacts client = blockService.client(clientId);
        final List<Map<String, Object>> open = jdbcTemplate.queryForList(
                "SELECT id, status FROM m_privacy_erasure WHERE client_id = ? AND status IN (?, ?) ORDER BY id DESC FOR UPDATE", clientId,
                ErasureConstants.STATUS_QUEUED, ErasureConstants.STATUS_REQUESTED);
        if (!open.isEmpty() && ErasureConstants.STATUS_REQUESTED.equals(open.get(0).get("status"))) {
            throw new GeneralPlatformDomainRuleException("error.msg.privacy.erasure.already.requested",
                    "Erasure of this customer's data has already been requested and is waiting for approval.", clientId);
        }
        refuseIfBlocked(client, "requested");
        final Timestamp now = now();
        final int years = blockService.retentionYears();
        final LocalDate endsOn = ErasureBlockService.retentionEndsOn(client.closedOn(), years);
        final Long erasureId;
        if (open.isEmpty()) {
            jdbcTemplate.update("INSERT INTO m_privacy_erasure (client_id, status, closed_on_date, retention_years, retention_ends_on, "
                    + "queued_by, queued_on_utc, requested_by, requested_on_utc, request_reason, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                    clientId, ErasureConstants.STATUS_REQUESTED, sqlDate(client.closedOn()), years, sqlDate(endsOn), user.getId(), now,
                    user.getId(), now, reason);
            erasureId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM m_privacy_erasure WHERE client_id = ?", Long.class, clientId);
        } else {
            erasureId = ((Number) open.get(0).get("id")).longValue();
            jdbcTemplate.update(
                    "UPDATE m_privacy_erasure SET status = ?, closed_on_date = ?, retention_years = ?, retention_ends_on = ?, "
                            + "requested_by = ?, requested_on_utc = ?, request_reason = ?, version = version + 1 WHERE id = ?",
                    ErasureConstants.STATUS_REQUESTED, sqlDate(client.closedOn()), years, sqlDate(endsOn), user.getId(), now, reason,
                    erasureId);
        }
        log(user, clientId, "Erasure requested. Reason: " + reason);
        return result(command, clientId, erasureId, Map.of("status", ErasureConstants.STATUS_REQUESTED, "reason", reason));
    }

    @Transactional
    public CommandProcessingResult approve(Long erasureId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String note = text(command.json(), "approve", Set.of(ErasureConstants.NOTE_PARAM), ErasureConstants.NOTE_PARAM, false);
        final Map<String, Object> row = lockRequested(erasureId);
        final Long clientId = ((Number) row.get("client_id")).longValue();
        accessService.requireClientInScope(user, clientId);
        final Object requestedBy = row.get("requested_by");
        if (requestedBy instanceof Number n && n.longValue() == user.getId()) {
            throw new GeneralPlatformDomainRuleException("error.msg.privacy.erasure.same.user",
                    "You requested this erasure. A different user must approve it.", erasureId);
        }
        refuseIfBlocked(blockService.client(clientId), "approved");
        final Map<String, Object> erased = anonymiser.anonymise(clientId);
        final String scrub = engine.isConfigured() ? ErasureConstants.SCRUB_PENDING : ErasureConstants.SCRUB_NOT_CONFIGURED;
        erased.put("fraudEngine", scrub);
        final Timestamp now = now();
        jdbcTemplate.update(
                "UPDATE m_privacy_erasure SET status = ?, approved_by = ?, approved_on_utc = ?, approval_note = ?, "
                        + "erased_on_utc = ?, erased_summary = ?, engine_scrub_status = ?, version = version + 1 WHERE id = ?",
                ErasureConstants.STATUS_ERASED, user.getId(), now, note, now, GSON.toJson(erased), scrub, erasureId);
        log(user, clientId, "Personal data erased (request " + erasureId + ")" + (note == null ? "." : ". Note: " + note));
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", ErasureConstants.STATUS_ERASED);
        changes.put("erased", erased);
        return result(command, clientId, erasureId, changes);
    }

    @Transactional
    public CommandProcessingResult reject(Long erasureId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String reason = text(command.json(), "reject", Set.of(ErasureConstants.REASON_PARAM), ErasureConstants.REASON_PARAM, true);
        final Map<String, Object> row = lockRequested(erasureId);
        final Long clientId = ((Number) row.get("client_id")).longValue();
        accessService.requireClientInScope(user, clientId);
        jdbcTemplate.update("UPDATE m_privacy_erasure SET status = ?, rejected_by = ?, rejected_on_utc = ?, reject_reason = ?, "
                + "version = version + 1 WHERE id = ?", ErasureConstants.STATUS_REJECTED, user.getId(), now(), reason, erasureId);
        log(user, clientId, "Erasure request " + erasureId + " rejected. Reason: " + reason);
        return result(command, clientId, erasureId, Map.of("status", ErasureConstants.STATUS_REJECTED, "reason", reason));
    }

    /** Places (active true) or releases (active false) a legal hold on the customer's data, with a reason. */
    @Transactional
    public CommandProcessingResult setLegalHold(Long clientId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String json = StringUtils.isBlank(command.json()) ? "{}" : command.json();
        final String reason = text(json, "legalhold", Set.of(ErasureConstants.ACTIVE_PARAM, ErasureConstants.REASON_PARAM),
                ErasureConstants.REASON_PARAM, true);
        final Boolean active = fromJsonHelper.extractBooleanNamed(ErasureConstants.ACTIVE_PARAM, fromJsonHelper.parse(json));
        if (active == null) {
            final DataValidatorBuilder validator = new DataValidatorBuilder(new ArrayList<>()).resource("privacy.erasure.legalhold");
            validator.reset().parameter(ErasureConstants.ACTIVE_PARAM).value(null).notNull();
            validator.throwValidationErrors();
        }
        accessService.requireClientInScope(user, clientId);
        blockService.client(clientId);
        final List<Long> current = jdbcTemplate.queryForList(
                "SELECT id FROM m_privacy_legal_hold WHERE client_id = ? AND released_on_utc IS NULL ORDER BY id FOR UPDATE", Long.class,
                clientId);
        final Long holdId;
        if (Boolean.TRUE.equals(active)) {
            if (!current.isEmpty()) {
                throw new GeneralPlatformDomainRuleException("error.msg.privacy.legalhold.exists",
                        "A legal hold is already in force on this customer's data.", clientId);
            }
            jdbcTemplate.update("INSERT INTO m_privacy_legal_hold (client_id, reason, placed_by, placed_on_utc) VALUES (?, ?, ?, ?)",
                    clientId, reason, user.getId(), now());
            holdId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM m_privacy_legal_hold WHERE client_id = ?", Long.class, clientId);
        } else {
            if (current.isEmpty()) {
                throw new GeneralPlatformDomainRuleException("error.msg.privacy.legalhold.none",
                        "There is no legal hold on this customer's data to release.", clientId);
            }
            holdId = current.get(0);
            jdbcTemplate.update("UPDATE m_privacy_legal_hold SET released_by = ?, released_on_utc = ?, release_reason = ? "
                    + "WHERE client_id = ? AND released_on_utc IS NULL", user.getId(), now(), reason, clientId);
        }
        return result(command, clientId, holdId, Map.of("active", active, "reason", reason));
    }

    // ---- Fraud engine and the nightly job

    /**
     * Asks the fraud engine to scrub an erased customer. Runs after the approval is saved, and again from the nightly
     * job while the engine could not be reached.
     */
    public boolean scrubInEngine(Long erasureId) {
        final List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT client_id FROM m_privacy_erasure WHERE id = ? AND status = ? AND engine_scrub_status = ?", erasureId,
                ErasureConstants.STATUS_ERASED, ErasureConstants.SCRUB_PENDING);
        if (rows.isEmpty() || !engine.isConfigured()) {
            return false;
        }
        final Long clientId = ((Number) rows.get(0).get("client_id")).longValue();
        try {
            engine.scrub(clientId);
            jdbcTemplate
                    .update("UPDATE m_privacy_erasure SET engine_scrub_status = ?, engine_scrubbed_on_utc = ?, engine_scrub_error = NULL "
                            + "WHERE id = ?", ErasureConstants.SCRUB_DONE, now(), erasureId);
            return true;
        } catch (FraudEngineClient.EngineUnavailableException e) {
            log.warn("Erasure {}: fraud engine scrub failed, will retry: {}", erasureId, e.getMessage());
            jdbcTemplate.update("UPDATE m_privacy_erasure SET engine_scrub_error = ? WHERE id = ?", StringUtils.left(e.getMessage(), 500),
                    erasureId);
            return false;
        }
    }

    /**
     * The nightly Privacy Retention job: queues closed customers whose retention period has ended (and who are not
     * queued, requested or erased already) and retries pending scrubs in the fraud engine. Customers erased before
     * linked data and the audit trail were part of an erasure get that step once. Never erases anyone else.
     */
    public RunSummary runRetention() {
        final int years = blockService.retentionYears();
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final LocalDate closedOnOrBefore = today.minusYears(years);
        final List<Map<String, Object>> due = jdbcTemplate.queryForList(
                "SELECT c.id, c.closedon_date FROM m_client c WHERE c.status_enum = ? "
                        + "AND c.closedon_date IS NOT NULL AND c.closedon_date <= ? AND NOT EXISTS (SELECT 1 FROM m_privacy_erasure e "
                        + "WHERE e.client_id = c.id AND e.status IN (?, ?, ?)) ORDER BY c.id",
                ErasureBlockService.CLIENT_CLOSED, sqlDate(closedOnOrBefore), ErasureConstants.STATUS_QUEUED,
                ErasureConstants.STATUS_REQUESTED, ErasureConstants.STATUS_ERASED);
        final Timestamp now = now();
        for (Map<String, Object> row : due) {
            final LocalDate closedOn = ErasureBlockService.toLocalDate(row.get("closedon_date"));
            jdbcTemplate.update(
                    "INSERT INTO m_privacy_erasure (client_id, status, closed_on_date, retention_years, retention_ends_on, "
                            + "queued_on_utc, version) VALUES (?, ?, ?, ?, ?, ?, 0)",
                    row.get("id"), ErasureConstants.STATUS_QUEUED, sqlDate(closedOn), years,
                    sqlDate(ErasureBlockService.retentionEndsOn(closedOn, years)), now);
        }
        completeEarlierErasures();
        int scrubbed = 0;
        int failed = 0;
        for (Long id : jdbcTemplate.queryForList(
                "SELECT id FROM m_privacy_erasure WHERE status = ? AND engine_scrub_status = ? ORDER BY id", Long.class,
                ErasureConstants.STATUS_ERASED, ErasureConstants.SCRUB_PENDING)) {
            if (scrubInEngine(id)) {
                scrubbed++;
            } else {
                failed++;
            }
        }
        log.info("Privacy Retention: {} customers queued for erasure, {} scrubbed in the fraud engine, {} scrubs pending", due.size(),
                scrubbed, failed);
        return new RunSummary(due.size(), scrubbed, failed);
    }

    /** The step added later, for customers who were erased without it. A legal hold placed since then stops it. */
    private void completeEarlierErasures() {
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT e.id, e.client_id, e.erased_summary FROM m_privacy_erasure e "
                        + "WHERE e.status = ? AND (e.erased_summary IS NULL OR e.erased_summary NOT LIKE ?) AND NOT EXISTS (SELECT 1 FROM "
                        + "m_privacy_legal_hold h WHERE h.client_id = e.client_id AND h.released_on_utc IS NULL) ORDER BY e.id",
                ErasureConstants.STATUS_ERASED, "%\"" + LinkedDataEraser.AUDIT_ENTRIES + "\"%")) {
            final Object before = row.get("erased_summary");
            final JsonObject summary = before == null ? new JsonObject() : JsonParser.parseString(before.toString()).getAsJsonObject();
            final Map<String, Object> erased = linkedDataEraser.erase(((Number) row.get("client_id")).longValue());
            erased.forEach((kind, count) -> summary.add(kind, GSON.toJsonTree(count)));
            jdbcTemplate.update("UPDATE m_privacy_erasure SET erased_summary = ? WHERE id = ?", GSON.toJson(summary), row.get("id"));
            log.info("Erasure {}: linked data and audit trail cleaned", row.get("id"));
        }
    }

    // ---- Helpers

    private void refuseIfBlocked(ClientFacts client, String step) {
        final List<ErasureBlock> blocks = blockService.blocks(client, true);
        if (!blocks.isEmpty()) {
            final StringBuilder message = new StringBuilder("The customer's data cannot be erased");
            message.append(blocks.size() == 1 ? ": " : ":");
            if (blocks.size() == 1) {
                message.append(blocks.get(0).message());
            } else {
                blocks.forEach(b -> message.append("\n- ").append(b.message()));
            }
            throw new GeneralPlatformDomainRuleException("error.msg.privacy.erasure.blocked", message.toString(), client.id(), step,
                    blocks.stream().map(ErasureBlock::code).toList());
        }
    }

    private Map<String, Object> lockRequested(Long erasureId) {
        final List<Map<String, Object>> rows = jdbcTemplate
                .queryForList("SELECT id, client_id, status, requested_by FROM m_privacy_erasure WHERE id = ? FOR UPDATE", erasureId);
        if (rows.isEmpty()) {
            throw new ErasureNotFoundException(erasureId);
        }
        if (!ErasureConstants.STATUS_REQUESTED.equals(rows.get(0).get("status"))) {
            throw new GeneralPlatformDomainRuleException("error.msg.privacy.erasure.not.requested",
                    "Only a requested erasure can be approved or rejected. This one is "
                            + String.valueOf(rows.get(0).get("status")).toLowerCase(Locale.ROOT) + ".",
                    erasureId);
        }
        return rows.get(0);
    }

    private Map<String, Object> legalHold(Long clientId) {
        final List<Map<String, Object>> rows = rows("SELECT h.id, h.reason, h.placed_on_utc AS placed_on, u.username AS placed_by "
                + "FROM m_privacy_legal_hold h LEFT JOIN m_appuser u ON u.id = h.placed_by WHERE h.client_id = ? AND h.released_on_utc IS NULL "
                + "ORDER BY h.id", clientId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> find(Long erasureId) {
        final List<Map<String, Object>> rows = rows(ERASURE_SQL + " WHERE e.id = ?", erasureId);
        if (rows.isEmpty()) {
            throw new ErasureNotFoundException(erasureId);
        }
        return rows.get(0);
    }

    private List<Map<String, Object>> rows(String sql, Object... args) {
        final List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> raw : jdbcTemplate.queryForList(sql, args)) {
            final Map<String, Object> row = ExportFormat.row(raw);
            final Object summary = row.remove("erasedSummary");
            if (summary != null) {
                row.put("erased", JsonParser.parseString(summary.toString()));
            }
            rows.add(row);
        }
        return rows;
    }

    private String text(String json, String resource, Set<String> supported, String name, boolean required) {
        final String body = StringUtils.isBlank(json) ? "{}" : json;
        fromJsonHelper.checkForUnsupportedParameters(new TypeToken<Map<String, Object>>() {}.getType(), body, supported);
        final JsonElement element = fromJsonHelper.parse(body);
        final String value = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(name, element));
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("privacy.erasure." + resource);
        if (required) {
            validator.reset().parameter(name).value(value).notBlank().notExceedingLengthOf(ErasureConstants.TEXT_MAX_LENGTH);
        } else {
            validator.reset().parameter(name).value(value).ignoreIfNull().notExceedingLengthOf(ErasureConstants.TEXT_MAX_LENGTH);
        }
        validator.throwValidationErrors();
        return value;
    }

    private void log(AppUser user, Long clientId, String detail) {
        accessLogService.record(user.getId(), clientId, PrivacyItem.ERASURE, detail, false, PrivacyRequestInfo.ipAddress(null),
                PrivacyRequestInfo.correlationId());
    }

    private static CommandProcessingResult result(JsonCommand command, Long clientId, Long entityId, Map<String, Object> changes) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(entityId)
                .with(new LinkedHashMap<>(changes)).build();
    }

    private static Timestamp now() {
        return Timestamp.valueOf(DateUtils.getAuditLocalDateTime());
    }

    private static java.sql.Date sqlDate(LocalDate date) {
        return date == null ? null : java.sql.Date.valueOf(date);
    }

    private static final String ERASURE_SQL = "SELECT e.id, e.client_id, c.display_name AS client_name, c.account_no, o.name AS office, "
            + "e.status, e.closed_on_date, e.retention_years, e.retention_ends_on, e.queued_on_utc AS queued_on, "
            + "qu.username AS queued_by, e.requested_on_utc AS requested_on, e.requested_by AS requested_by_id, ru.username AS requested_by, "
            + "e.request_reason, e.approved_on_utc AS approved_on, au.username AS approved_by, e.approval_note, "
            + "e.rejected_on_utc AS rejected_on, ju.username AS rejected_by, e.reject_reason, e.erased_on_utc AS erased_on, "
            + "e.erased_summary, e.engine_scrub_status, e.engine_scrubbed_on_utc AS engine_scrubbed_on "
            + "FROM m_privacy_erasure e JOIN m_client c ON c.id = e.client_id JOIN m_office o ON o.id = c.office_id "
            + "LEFT JOIN m_appuser qu ON qu.id = e.queued_by LEFT JOIN m_appuser ru ON ru.id = e.requested_by "
            + "LEFT JOIN m_appuser au ON au.id = e.approved_by LEFT JOIN m_appuser ju ON ju.id = e.rejected_by";
}
