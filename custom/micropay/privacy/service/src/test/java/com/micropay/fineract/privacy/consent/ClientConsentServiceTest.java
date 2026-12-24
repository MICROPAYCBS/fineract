/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.consent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.privacy.consent.ClientConsentService.Option;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.KeyHolder;

/**
 * Recording, reading and checking consent. The database is mocked: the tests check which changes are refused, what is
 * written, and that a purpose without a record counts as not given.
 */
@ExtendWith(MockitoExtension.class)
class ClientConsentServiceTest {

    private static final long CLIENT_ID = 21L;
    private static final long USER_ID = 7L;
    private static final long MAKER_ID = 8L;
    private static final long SMS = 2L;
    private static final long RETIRED_PURPOSE = 3L;
    private static final long UNUSED_PURPOSE = 4L;
    private static final long BRANCH = 11L;
    private static final long RETIRED_CHANNEL = 12L;
    private static final long DOCUMENT_ID = 77L;
    private static final long NEW_ID = 55L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PrivacyAccessService accessService;
    @Mock
    private PrivacyAccessLogService accessLog;
    @Mock
    private AppUser user;
    @Mock
    private PreparedStatement insert;

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private ClientConsentService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 23))));
        this.service = new ClientConsentService(this.context, this.jdbcTemplate, this.fromJsonHelper, this.accessService, this.accessLog);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        codes(ConsentPurpose.CODE_NAME, new Option(1L, "CORE_PROCESSING", "Core processing", true),
                new Option(SMS, "MARKETING_SMS", "Marketing by SMS", true), new Option(RETIRED_PURPOSE, "FAX", "Marketing by fax", false),
                new Option(UNUSED_PURPOSE, "TELEX", "Marketing by telex", false));
        codes(ClientConsentService.CHANNEL_CODE_NAME, new Option(BRANCH, "BRANCH_PAPER", "Branch, paper form", true),
                new Option(RETIRED_CHANNEL, "TELEGRAM", "Telegram", false));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void codes(final String codeName, final Option... options) {
        lenient().when(this.jdbcTemplate.query(contains("WHERE c.code_name = ?"), ArgumentMatchers.<RowMapper<Option>>any(),
                eq((Object) codeName))).thenReturn(List.of(options));
    }

    private static ConsentRecord consent(final long id, final long purposeId, final ConsentStatus status, final LocalDate date) {
        return new ConsentRecord(id, purposeId, "MARKETING_SMS", "Marketing by SMS", status, date, BRANCH, "BRANCH_PAPER",
                "Branch, paper form", null, null, null, USER_ID, "teller", LocalDateTime.of(2026, 1, 10, 9, 30));
    }

    /** The client's records for the SMS purpose, as the check before a change reads them. */
    private void earlier(final ConsentRecord... records) {
        when(this.jdbcTemplate.query(contains("AND cc.purpose_cv_id = ?"), ArgumentMatchers.<RowMapper<ConsentRecord>>any(),
                eq((Object) CLIENT_ID), eq((Object) SMS))).thenReturn(List.of(records));
    }

    /** All the client's records, as the read returns them. */
    private void recorded(final ConsentRecord... records) {
        when(this.jdbcTemplate.query(contains("WHERE cc.client_id = ? ORDER BY cc.id"), ArgumentMatchers.<RowMapper<ConsentRecord>>any(),
                eq((Object) CLIENT_ID))).thenReturn(List.of(records));
    }

    private void insertSucceeds() throws SQLException {
        final Connection connection = mock(Connection.class);
        when(connection.prepareStatement(contains("INSERT INTO m_client_consent"), any(String[].class))).thenReturn(this.insert);
        doAnswer(call -> {
            call.getArgument(0, PreparedStatementCreator.class).createPreparedStatement(connection);
            call.getArgument(1, KeyHolder.class).getKeyList().add(new HashMap<>(Map.of("id", NEW_ID)));
            return 1;
        }).when(this.jdbcTemplate).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
    }

    private JsonCommand command(final Long commandId, final String json) {
        return JsonCommand.fromExistingCommand(commandId, json, this.fromJsonHelper.parse(json), this.fromJsonHelper, "CLIENTCONSENT",
                CLIENT_ID, null, null, null, null, null, null, null);
    }

    private static String body(final long purposeId, final long channelId, final String date, final String extra) {
        return "{\"purposeId\":" + purposeId + ",\"channelId\":" + channelId + ",\"consentDate\":\"" + date
                + "\",\"dateFormat\":\"yyyy-MM-dd\",\"locale\":\"en\"" + extra + "}";
    }

    private void assertNothingWritten() {
        verify(this.jdbcTemplate, never()).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
    }

    private void assertRefused(final ConsentStatus change, final String date, final String code) {
        final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.record(CLIENT_ID, command(null, body(SMS, BRANCH, date, "")), change));
        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.privacy.consent." + code);
        assertNothingWritten();
    }

    private void assertInvalid(final String json, final String parameter) {
        final PlatformApiDataValidationException invalid = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.record(CLIENT_ID, command(null, json), ConsentStatus.GIVEN));
        assertThat(invalid.getErrors()).extracting("parameterName").contains(parameter);
        assertNothingWritten();
    }

    // ---- record

    @Test
    void givingConsentAddsARecord() throws SQLException {
        earlier();
        insertSucceeds();

        final CommandProcessingResult result = this.service.record(CLIENT_ID,
                command(null, body(SMS, BRANCH, "2026-12-01", ",\"notes\":\"  Signed form  \"")), ConsentStatus.GIVEN);

        verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        verify(this.insert).setLong(1, CLIENT_ID);
        verify(this.insert).setLong(2, SMS);
        verify(this.insert).setString(3, "GIVEN");
        verify(this.insert).setObject(4, Date.valueOf("2026-12-01"));
        verify(this.insert).setLong(5, BRANCH);
        verify(this.insert).setObject(6, null);
        verify(this.insert).setString(7, "Signed form");
        verify(this.insert).setLong(8, USER_ID);
        verify(this.insert).setObject(10, null);
        assertThat(result.getResourceId()).isEqualTo(NEW_ID);
        assertThat(result.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(result.getChanges()).containsEntry("purpose", "MARKETING_SMS").containsEntry("status", "GIVEN")
                .containsEntry("consentDate", "2026-12-01").containsEntry("channel", "BRANCH_PAPER");
    }

    @Test
    void anApprovedChangeIsRecordedAsCapturedByItsMaker() throws SQLException {
        earlier(consent(1L, SMS, ConsentStatus.GIVEN, LocalDate.of(2026, 1, 10)));
        insertSucceeds();
        when(this.jdbcTemplate.queryForList(contains("SELECT maker_id"), eq(Long.class), eq((Object) 900L))).thenReturn(List.of(MAKER_ID));

        this.service.record(CLIENT_ID, command(900L, body(SMS, BRANCH, "2026-12-01", "")), ConsentStatus.WITHDRAWN);

        verify(this.insert).setString(3, "WITHDRAWN");
        verify(this.insert).setLong(8, MAKER_ID);
        verify(this.insert).setObject(10, 900L);
    }

    @Test
    void evidenceMustBeOneOfTheClientsDocuments() throws SQLException {
        final String json = body(SMS, BRANCH, "2026-12-01", ",\"evidenceDocumentId\":" + DOCUMENT_ID);
        when(this.jdbcTemplate.queryForObject(contains("FROM m_document"), eq(Integer.class), eq((Object) DOCUMENT_ID),
                eq((Object) CLIENT_ID))).thenReturn(0, 1);
        assertInvalid(json, "evidenceDocumentId");

        earlier();
        insertSucceeds();
        this.service.record(CLIENT_ID, command(null, json), ConsentStatus.GIVEN);

        verify(this.insert).setObject(6, DOCUMENT_ID);
    }

    @Test
    void changesThatDoNotFollowFromTheLastRecordAreRefused() {
        earlier(consent(1L, SMS, ConsentStatus.GIVEN, LocalDate.of(2026, 6, 1)));

        assertRefused(ConsentStatus.GIVEN, "2026-12-01", "already.given");
        assertRefused(ConsentStatus.WITHDRAWN, "2026-05-31", "consentDate.before.last.change");
        assertRefused(ConsentStatus.WITHDRAWN, "2999-01-01", "consentDate.in.future");
    }

    @Test
    void consentNeverGivenCannotBeWithdrawn() {
        earlier();

        assertRefused(ConsentStatus.WITHDRAWN, "2026-12-01", "not.given");
    }

    @Test
    void unknownOrRetiredPurposesAndChannelsAreRefused() {
        assertInvalid(body(99L, BRANCH, "2026-12-01", ""), "purposeId");
        assertInvalid(body(RETIRED_PURPOSE, BRANCH, "2026-12-01", ""), "purposeId");
        assertInvalid(body(SMS, 99L, "2026-12-01", ""), "channelId");
        assertInvalid(body(SMS, RETIRED_CHANNEL, "2026-12-01", ""), "channelId");
    }

    @Test
    void purposeChannelAndDateAreRequired() {
        final PlatformApiDataValidationException invalid = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.record(CLIENT_ID, command(null, "{}"), ConsentStatus.GIVEN));

        assertThat(invalid.getErrors()).extracting("parameterName").contains("purposeId", "channelId", "consentDate");
        assertNothingWritten();
    }

    @Test
    void notesHaveAMaximumLength() {
        assertInvalid(body(SMS, BRANCH, "2026-12-01", ",\"notes\":\"" + "x".repeat(ClientConsentService.NOTES_MAX_LENGTH + 1) + "\""),
                "notes");
    }

    @Test
    void theStatusCannotBeSentInTheBody() {
        assertThrows(UnsupportedParameterException.class, () -> this.service.record(CLIENT_ID,
                command(null, body(SMS, BRANCH, "2026-12-01", ",\"status\":\"GIVEN\"")), ConsentStatus.WITHDRAWN));
        assertNothingWritten();
    }

    @Test
    void aClientOutsideTheUsersOfficeIsRefusedBeforeAnythingIsRead() {
        doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(this.user, CLIENT_ID);

        assertThrows(ClientNotFoundException.class,
                () -> this.service.record(CLIENT_ID, command(null, body(SMS, BRANCH, "2026-12-01", "")), ConsentStatus.GIVEN));
        assertThrows(ClientNotFoundException.class, () -> this.service.consents(CLIENT_ID, null));

        verify(this.jdbcTemplate, never()).query(contains("m_client_consent"), ArgumentMatchers.<RowMapper<ConsentRecord>>any(),
                any(Object[].class));
        assertNothingWritten();
        verifyNoInteractions(this.accessLog);
    }

    // ---- hasConsent

    @Test
    void onlyALatestRecordThatGivesConsentCounts() {
        when(this.jdbcTemplate.queryForList(contains("ORDER BY cc.id DESC LIMIT 1"), eq(String.class), eq((Object) CLIENT_ID),
                eq((Object) ConsentPurpose.CODE_NAME), eq((Object) "CREDIT_BUREAU_SHARING")))
                .thenReturn(List.of("GIVEN")).thenReturn(List.of("WITHDRAWN")).thenReturn(List.of());

        assertThat(this.service.hasConsent(CLIENT_ID, ConsentPurpose.CREDIT_BUREAU_SHARING)).isTrue();
        assertThat(this.service.hasConsent(CLIENT_ID, ConsentPurpose.CREDIT_BUREAU_SHARING)).isFalse();
        assertThat(this.service.hasConsent(CLIENT_ID, ConsentPurpose.CREDIT_BUREAU_SHARING)).isFalse();
        assertThat(this.service.hasConsent(null, ConsentPurpose.CREDIT_BUREAU_SHARING)).isFalse();
        assertThat(this.service.hasConsent(CLIENT_ID, null)).isFalse();
    }

    // ---- read

    @Test
    @SuppressWarnings("unchecked")
    void consentsShowWhatIsInForceAndTheHistoryNewestFirst() {
        recorded(consent(1L, SMS, ConsentStatus.GIVEN, LocalDate.of(2026, 1, 10)),
                consent(2L, SMS, ConsentStatus.WITHDRAWN, LocalDate.of(2026, 6, 1)),
                consent(3L, RETIRED_PURPOSE, ConsentStatus.GIVEN, LocalDate.of(2026, 7, 1)));

        final Map<String, Object> consents = this.service.consents(CLIENT_ID, "10.0.0.5, 10.0.0.1");

        final List<Map<String, Object>> current = (List<Map<String, Object>>) consents.get("current");
        // A retired purpose is listed only when the client has a record for it.
        assertThat(current).extracting(row -> ((Map<String, Object>) row.get("purpose")).get("id")).containsExactly(1L, SMS,
                RETIRED_PURPOSE);
        assertThat(current.get(0)).containsEntry("status", "NOT_RECORDED").containsEntry("given", false).containsEntry("lastChange", null);
        assertThat((Map<String, Object>) current.get(0).get("purpose")).containsEntry("informationOnly", true);
        assertThat(current.get(1)).containsEntry("status", "WITHDRAWN").containsEntry("given", false)
                .containsEntry("givenOnDate", "2026-01-10").containsEntry("withdrawnOnDate", "2026-06-01");
        assertThat(current.get(2)).containsEntry("status", "GIVEN").containsEntry("given", true);

        final List<Map<String, Object>> history = (List<Map<String, Object>>) consents.get("history");
        assertThat(history).extracting(row -> row.get("id")).containsExactly(3L, 2L, 1L);
        assertThat(history.get(2)).containsEntry("capturedOn", "2026-01-10T09:30:00Z").containsEntry("capturedBy", "teller")
                .containsEntry("evidenceDocument", null);

        verify(this.user).validateHasReadPermission("CLIENTCONSENT");
        verify(this.accessLog).record(USER_ID, CLIENT_ID, PrivacyItem.CONSENTS, null, false, "10.0.0.5", null);
    }

    @Test
    void readingConsentsNeedsThePermission() {
        doThrow(new NoAuthorizationException("no")).when(this.user).validateHasReadPermission("CLIENTCONSENT");

        assertThrows(NoAuthorizationException.class, () -> this.service.consents(CLIENT_ID, null));

        verifyNoInteractions(this.accessService, this.accessLog);
    }

    @Test
    void aRowIsReadWithItsMissingValues() throws SQLException {
        recorded();
        this.service.consentData(CLIENT_ID);
        final ArgumentCaptor<RowMapper<ConsentRecord>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(contains("WHERE cc.client_id = ? ORDER BY cc.id"), mapper.capture(), eq((Object) CLIENT_ID));
        final ResultSet rs = mock(ResultSet.class);
        lenient().when(rs.getLong("id")).thenReturn(5L);
        lenient().when(rs.getString("status")).thenReturn("GIVEN");
        lenient().when(rs.getDate("consent_date")).thenReturn(Date.valueOf("2026-12-01"));

        final ConsentRecord bare = mapper.getValue().mapRow(rs, 0);

        assertThat(bare.id()).isEqualTo(5L);
        assertThat(bare.status()).isEqualTo(ConsentStatus.GIVEN);
        assertThat(bare.purposeKey()).isEmpty();
        assertThat(bare.evidenceDocumentId()).isNull();
        assertThat(bare.capturedById()).isNull();
        assertThat(bare.capturedOnUtc()).isNull();

        when(rs.getObject("evidence_document_id")).thenReturn(DOCUMENT_ID);
        when(rs.getLong("evidence_document_id")).thenReturn(DOCUMENT_ID);
        when(rs.getObject("captured_by_appuser_id")).thenReturn(USER_ID);
        when(rs.getLong("captured_by_appuser_id")).thenReturn(USER_ID);
        when(rs.getTimestamp("captured_on_utc")).thenReturn(Timestamp.valueOf("2026-12-01 08:00:00"));

        final ConsentRecord full = mapper.getValue().mapRow(rs, 0);

        assertThat(full.evidenceDocumentId()).isEqualTo(DOCUMENT_ID);
        assertThat(full.capturedById()).isEqualTo(USER_ID);
        assertThat(full.capturedOnUtc()).isEqualTo(LocalDateTime.of(2026, 12, 1, 8, 0));
    }

    // ---- template

    private void permissions(final String... held) {
        final Set<String> codes = Set.of(held);
        when(this.user.hasNotPermissionForAnyOf(any(String[].class)))
                .thenAnswer(call -> Arrays.stream(call.getArguments()).noneMatch(codes::contains));
    }

    @ParameterizedTest
    @ValueSource(strings = { "READ_CLIENTCONSENT", "CREATE_CLIENTCONSENT", "WITHDRAW_CLIENTCONSENT", "ALL_FUNCTIONS_READ" })
    void theOptionsAreForAnyoneWhoWorksWithConsent(final String permission) {
        permissions(permission);

        assertThat(this.service.template()).containsKeys("purposeOptions", "channelOptions");

        verify(this.jdbcTemplate).query(contains("AND cv.is_active = TRUE"), ArgumentMatchers.<RowMapper<Option>>any(),
                eq((Object) ConsentPurpose.CODE_NAME));
    }

    @Test
    void theOptionsAreRefusedToOthers() {
        permissions("READ_CLIENT");

        assertThrows(NoAuthorizationException.class, () -> this.service.template());

        verifyNoInteractions(this.jdbcTemplate);
    }
}
