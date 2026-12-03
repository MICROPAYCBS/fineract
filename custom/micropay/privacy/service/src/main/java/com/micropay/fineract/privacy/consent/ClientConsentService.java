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
package com.micropay.fineract.privacy.consent;

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacyRequestInfo;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Clients' consent records: one row per change in m_client_consent, never updated. The latest record per purpose is in
 * force; with no record, consent is treated as not given. Other modules check consent with {@link #hasConsent}.
 */
@Service
@RequiredArgsConstructor
public class ClientConsentService {

    public static final String CHANNEL_CODE_NAME = "ConsentChannel";
    public static final String PURPOSE_ID = "purposeId";
    public static final String CHANNEL_ID = "channelId";
    public static final String CONSENT_DATE = "consentDate";
    public static final String EVIDENCE_DOCUMENT_ID = "evidenceDocumentId";
    public static final String NOTES = "notes";
    public static final int NOTES_MAX_LENGTH = 500;

    private static final Set<String> PARAMETERS = Set.of(PURPOSE_ID, CHANNEL_ID, CONSENT_DATE, EVIDENCE_DOCUMENT_ID, NOTES, "dateFormat",
            "locale");
    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'");
    private static final String RECORDS_SQL = "SELECT cc.id, cc.purpose_cv_id, p.code_description AS purpose_key, p.code_value AS purpose_name, "
            + "cc.status, cc.consent_date, cc.channel_cv_id, ch.code_description AS channel_key, ch.code_value AS channel_name, "
            + "cc.evidence_document_id, d.name AS document_name, cc.notes, cc.captured_by_appuser_id, u.username, cc.captured_on_utc "
            + "FROM m_client_consent cc JOIN m_code_value p ON p.id = cc.purpose_cv_id JOIN m_code_value ch ON ch.id = cc.channel_cv_id "
            + "LEFT JOIN m_document d ON d.id = cc.evidence_document_id LEFT JOIN m_appuser u ON u.id = cc.captured_by_appuser_id ";

    /** A value of the ConsentPurpose or ConsentChannel code. */
    public record Option(long id, String key, String name, boolean active) {
    }

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;
    private final FromJsonHelper fromJsonHelper;
    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;

    /**
     * True when the client's latest record for the purpose gives consent. No record means no consent. Call it before
     * using a client's data for that purpose (for example before sending a client's data to a credit bureau).
     */
    public boolean hasConsent(Long clientId, ConsentPurpose purpose) {
        if (clientId == null || purpose == null) {
            return false;
        }
        final List<String> status = jdbcTemplate.queryForList(
                "SELECT cc.status FROM m_client_consent cc "
                        + "JOIN m_code_value cv ON cv.id = cc.purpose_cv_id JOIN m_code c ON c.id = cv.code_id "
                        + "WHERE cc.client_id = ? AND c.code_name = ? AND cv.code_description = ? ORDER BY cc.id DESC LIMIT 1",
                String.class, clientId, ConsentPurpose.CODE_NAME, purpose.name());
        return !status.isEmpty() && ConsentStatus.GIVEN.name().equals(status.get(0));
    }

    /**
     * The purposes and channels to choose from: {purposeOptions, channelOptions}. For anyone who may read, give or
     * withdraw.
     */
    public Map<String, Object> template() {
        if (context.authenticatedUser().hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_CLIENTCONSENT",
                "CREATE_CLIENTCONSENT", "WITHDRAW_CLIENTCONSENT")) {
            throw new NoAuthorizationException("User has no authority to see the consent options.");
        }
        final Map<String, Object> template = new LinkedHashMap<>();
        template.put("purposeOptions", options(ConsentPurpose.CODE_NAME, true).stream().map(ClientConsentService::purposeJson).toList());
        template.put("channelOptions", options(CHANNEL_CODE_NAME, true).stream().map(ClientConsentService::optionJson).toList());
        return template;
    }

    /**
     * The client's consent: {clientId, current (one per purpose, in the code's order), history (newest first)}. Needs
     * READ_CLIENTCONSENT; logged in the privacy access log.
     */
    public Map<String, Object> consents(Long clientId, String forwardedFor) {
        final AppUser user = context.authenticatedUser();
        user.validateHasReadPermission(PrivacyConstants.CONSENT_ENTITY);
        accessService.requireClientInScope(user, clientId);
        final Map<String, Object> result = consentData(clientId);
        accessLogService.record(user.getId(), clientId, PrivacyItem.CONSENTS, null, false, PrivacyRequestInfo.ipAddress(forwardedFor),
                PrivacyRequestInfo.correlationId());
        return result;
    }

    /**
     * The client's consent, without permission checks or logging (callers check and log): {clientId, current, history}.
     */
    public Map<String, Object> consentData(Long clientId) {
        final List<ConsentRecord> records = records(clientId);
        final List<Map<String, Object>> current = new ArrayList<>();
        for (Option purpose : options(ConsentPurpose.CODE_NAME, false)) {
            final List<ConsentRecord> ofPurpose = records.stream().filter(r -> r.purposeId() == purpose.id()).toList();
            if (!purpose.active() && ofPurpose.isEmpty()) {
                continue;
            }
            final ConsentHistory.Current now = ConsentHistory.current(ofPurpose);
            final Map<String, Object> row = new LinkedHashMap<>();
            row.put("purpose", purposeJson(purpose));
            row.put("status", now.status());
            row.put("given", now.given());
            row.put("givenOnDate", date(now.givenOnDate()));
            row.put("withdrawnOnDate", date(now.withdrawnOnDate()));
            row.put("lastChange", now.latest() == null ? null : recordJson(now.latest()));
            current.add(row);
        }
        final List<Map<String, Object>> history = new ArrayList<>();
        for (int i = records.size() - 1; i >= 0; i--) {
            history.add(recordJson(records.get(i)));
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("clientId", clientId);
        result.put("current", current);
        result.put("history", history);
        return result;
    }

    /**
     * Records that the client gave (CREATE_CLIENTCONSENT) or withdrew (WITHDRAW_CLIENTCONSENT) consent for a purpose.
     */
    @Transactional
    public CommandProcessingResult record(Long clientId, JsonCommand command, ConsentStatus change) {
        final AppUser user = context.authenticatedUser();
        accessService.requireClientInScope(user, clientId);
        final String json = StringUtils.isBlank(command.json()) ? "{}" : command.json();
        fromJsonHelper.checkForUnsupportedParameters(new TypeToken<Map<String, Object>>() {}.getType(), json, PARAMETERS);
        final JsonElement element = fromJsonHelper.parse(json);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("privacy.consent");
        final Long purposeId = fromJsonHelper.extractLongNamed(PURPOSE_ID, element);
        final Long channelId = fromJsonHelper.extractLongNamed(CHANNEL_ID, element);
        final Long documentId = fromJsonHelper.extractLongNamed(EVIDENCE_DOCUMENT_ID, element);
        final String notes = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTES, element));
        validator.reset().parameter(PURPOSE_ID).value(purposeId).notNull().longGreaterThanZero();
        validator.reset().parameter(CHANNEL_ID).value(channelId).notNull().longGreaterThanZero();
        validator.reset().parameter(NOTES).value(notes).ignoreIfNull().notExceedingLengthOf(NOTES_MAX_LENGTH);
        final LocalDate consentDate = fromJsonHelper.parameterExists(CONSENT_DATE, element)
                ? command.localDateValueOfParameterNamed(CONSENT_DATE)
                : null;
        validator.reset().parameter(CONSENT_DATE).value(consentDate).notNull();
        validator.throwValidationErrors();

        final Option purpose = option(ConsentPurpose.CODE_NAME, purposeId);
        if (purpose == null || !purpose.active()) {
            throw invalid(PURPOSE_ID, "is not a consent purpose", purposeId);
        }
        final Option channel = option(CHANNEL_CODE_NAME, channelId);
        if (channel == null || !channel.active()) {
            throw invalid(CHANNEL_ID, "is not a consent channel", channelId);
        }
        if (documentId != null && jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM m_document WHERE id = ? AND parent_entity_type = 'clients' " + "AND parent_entity_id = ?",
                Integer.class, documentId, clientId) == 0) {
            throw invalid(EVIDENCE_DOCUMENT_ID, "is not one of the client's documents", documentId);
        }
        final List<ConsentRecord> ofPurpose = jdbcTemplate.query(
                RECORDS_SQL + "WHERE cc.client_id = ? AND cc.purpose_cv_id = ? ORDER BY cc.id", ClientConsentService::row, clientId,
                purposeId);
        final ConsentRecord latest = ofPurpose.isEmpty() ? null : ofPurpose.get(ofPurpose.size() - 1);
        final String refusal = ConsentHistory.refusal(latest, change, consentDate, DateUtils.getLocalDateOfTenant());
        if (refusal != null) {
            throw refusal(refusal, purpose, latest);
        }

        final Long capturedBy = maker(command.commandId(), user.getId());
        final KeyHolder key = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            final var ps = connection.prepareStatement("INSERT INTO m_client_consent (client_id, purpose_cv_id, status, consent_date, "
                    + "channel_cv_id, evidence_document_id, notes, captured_by_appuser_id, captured_on_utc, command_id) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", new String[] { "id" });
            ps.setLong(1, clientId);
            ps.setLong(2, purposeId);
            ps.setString(3, change.name());
            ps.setObject(4, java.sql.Date.valueOf(consentDate));
            ps.setLong(5, channelId);
            ps.setObject(6, documentId);
            ps.setString(7, notes);
            ps.setLong(8, capturedBy);
            ps.setTimestamp(9, Timestamp.valueOf(DateUtils.getAuditLocalDateTime()));
            ps.setObject(10, command.commandId());
            return ps;
        }, key);
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("purpose", purpose.key());
        changes.put("status", change.name());
        changes.put(CONSENT_DATE, consentDate.toString());
        changes.put("channel", channel.key());
        final Number id = key.getKey();
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId)
                .withEntityId(id == null ? null : id.longValue()).with(changes).build();
    }

    private List<ConsentRecord> records(Long clientId) {
        return jdbcTemplate.query(RECORDS_SQL + "WHERE cc.client_id = ? ORDER BY cc.id", ClientConsentService::row, clientId);
    }

    private List<Option> options(String codeName, boolean activeOnly) {
        return jdbcTemplate.query(
                "SELECT cv.id, cv.code_description, cv.code_value, cv.is_active FROM m_code_value cv "
                        + "JOIN m_code c ON c.id = cv.code_id WHERE c.code_name = ?" + (activeOnly ? " AND cv.is_active = TRUE" : "")
                        + " ORDER BY cv.order_position, cv.id",
                (rs, n) -> new Option(rs.getLong(1), StringUtils.trimToEmpty(rs.getString(2)), rs.getString(3), rs.getBoolean(4)),
                codeName);
    }

    private Option option(String codeName, Long id) {
        return options(codeName, false).stream().filter(o -> o.id() == id).findFirst().orElse(null);
    }

    /**
     * Who captured the change: the maker of the command (the user who asked for it under maker-checker), else the user.
     */
    private Long maker(Long commandId, Long userId) {
        if (commandId == null) {
            return userId;
        }
        final List<Long> makers = jdbcTemplate.queryForList("SELECT maker_id FROM m_portfolio_command_source WHERE id = ?", Long.class,
                commandId);
        return makers.isEmpty() || makers.get(0) == null ? userId : makers.get(0);
    }

    private static ConsentRecord row(ResultSet rs, int n) throws SQLException {
        final Timestamp captured = rs.getTimestamp("captured_on_utc");
        final Long document = rs.getObject("evidence_document_id") == null ? null : rs.getLong("evidence_document_id");
        final Long capturedBy = rs.getObject("captured_by_appuser_id") == null ? null : rs.getLong("captured_by_appuser_id");
        return new ConsentRecord(rs.getLong("id"), rs.getLong("purpose_cv_id"), StringUtils.trimToEmpty(rs.getString("purpose_key")),
                rs.getString("purpose_name"), ConsentStatus.valueOf(rs.getString("status")), rs.getDate("consent_date").toLocalDate(),
                rs.getLong("channel_cv_id"), StringUtils.trimToEmpty(rs.getString("channel_key")), rs.getString("channel_name"), document,
                rs.getString("document_name"), rs.getString("notes"), capturedBy, rs.getString("username"),
                captured == null ? null : captured.toLocalDateTime());
    }

    private static Map<String, Object> optionJson(Option option) {
        final Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", option.id());
        json.put("key", option.key());
        json.put("name", option.name());
        return json;
    }

    private static Map<String, Object> purposeJson(Option option) {
        final Map<String, Object> json = optionJson(option);
        final ConsentPurpose purpose = ConsentPurpose.fromKey(option.key());
        json.put("informationOnly", purpose != null && purpose.informationOnly());
        return json;
    }

    private static Map<String, Object> recordJson(ConsentRecord r) {
        final Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", r.id());
        json.put("purpose", optionJson(new Option(r.purposeId(), r.purposeKey(), r.purposeName(), true)));
        json.put("status", r.status().name());
        json.put(CONSENT_DATE, date(r.consentDate()));
        json.put("channel", optionJson(new Option(r.channelId(), r.channelKey(), r.channelName(), true)));
        if (r.evidenceDocumentId() == null) {
            json.put("evidenceDocument", null);
        } else {
            final Map<String, Object> document = new LinkedHashMap<>();
            document.put("id", r.evidenceDocumentId());
            document.put("name", r.evidenceDocumentName());
            json.put("evidenceDocument", document);
        }
        json.put(NOTES, r.notes());
        json.put("capturedById", r.capturedById());
        json.put("capturedBy", r.capturedByUsername());
        json.put("capturedOn", r.capturedOnUtc() == null ? null : ISO_UTC.format(r.capturedOnUtc().atOffset(ZoneOffset.UTC)));
        return json;
    }

    private static String date(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static PlatformApiDataValidationException invalid(String parameter, String what, Object value) {
        return new PlatformApiDataValidationException("validation.msg.privacy.consent." + parameter + ".invalid",
                "`" + parameter + "` " + what + ".", parameter, value);
    }

    private static GeneralPlatformDomainRuleException refusal(String code, Option purpose, ConsentRecord latest) {
        final String message = switch (code) {
            case "consentDate.in.future" -> "The consent date cannot be in the future.";
            case "consentDate.before.last.change" ->
                "The consent date cannot be before the last change for " + purpose.name() + " (" + latest.consentDate() + ").";
            case "already.given" -> "Consent for " + purpose.name() + " is already given.";
            case "not.given" -> "Consent for " + purpose.name() + " is not given, so it cannot be withdrawn.";
            default -> "The consent change cannot be recorded.";
        };
        return new GeneralPlatformDomainRuleException("error.msg.privacy.consent." + code, message, purpose.key());
    }
}
