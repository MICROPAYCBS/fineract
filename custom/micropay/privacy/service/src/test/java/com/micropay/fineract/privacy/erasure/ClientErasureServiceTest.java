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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import com.micropay.fineract.privacy.erasure.ClientErasureService.ErasureNotFoundException;
import com.micropay.fineract.privacy.erasure.ErasureBlockService.ClientFacts;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Approving and rejecting an erasure request, and placing and releasing a legal hold. The database is mocked: these
 * tests check the decisions (who may approve, which request, which blocks), what is written and what is never touched
 * when a step is refused. The anonymiser's own SQL is left to an integration test.
 */
@ExtendWith(MockitoExtension.class)
class ClientErasureServiceTest {

    private static final long ERASURE_ID = 31L;
    private static final long CLIENT_ID = 21L;
    private static final long APPROVER_ID = 7L;
    private static final long REQUESTER_ID = 8L;
    private static final String LOCK_ERASURE = "FROM m_privacy_erasure WHERE id = ? FOR UPDATE";
    private static final String LOCK_HOLDS = "FROM m_privacy_legal_hold WHERE client_id = ? AND released_on_utc IS NULL";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private PrivacyAccessService accessService;
    @Mock
    private PrivacyAccessLogService accessLog;
    @Mock
    private ErasureBlockService blockService;
    @Mock
    private ClientAnonymiser anonymiser;
    @Mock
    private LinkedDataEraser linkedDataEraser;
    @Mock
    private FraudEngineClient engine;

    private ClientErasureService service;
    private AppUser user;
    private ClientFacts client;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 23))));
        this.service = new ClientErasureService(this.jdbcTemplate, this.context, this.accessService, this.accessLog, this.blockService,
                this.anonymiser, this.linkedDataEraser, this.engine, new FromJsonHelper());
        this.user = mock(AppUser.class);
        lenient().when(this.user.getId()).thenReturn(APPROVER_ID);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        this.client = new ClientFacts(CLIENT_ID, "Jane Doe", "000000021", "Head Office", ErasureBlockService.CLIENT_CLOSED,
                LocalDate.of(2014, 6, 30));
        lenient().when(this.blockService.client(CLIENT_ID)).thenReturn(this.client);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static JsonCommand command(final String json) {
        final JsonCommand command = mock(JsonCommand.class);
        lenient().when(command.json()).thenReturn(json);
        lenient().when(command.commandId()).thenReturn(900L);
        return command;
    }

    /** The erasure request row as the lock query returns it. */
    private void erasure(final String status, final Long requestedBy) {
        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", ERASURE_ID);
        row.put("client_id", CLIENT_ID);
        row.put("status", status);
        row.put("requested_by", requestedBy);
        when(this.jdbcTemplate.queryForList(contains(LOCK_ERASURE), eq(ERASURE_ID))).thenReturn(List.of(row));
    }

    private void anonymiserErases() {
        final Map<String, Object> erased = new LinkedHashMap<>();
        erased.put("client", 1);
        erased.put("identifiers", 2);
        when(this.anonymiser.anonymise(CLIENT_ID)).thenReturn(erased);
    }

    /** The arguments of the one update whose SQL contains the text. */
    private Object[] updateArgs(final String sql) {
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).update(contains(sql), args.capture());
        return args.getValue();
    }

    private void assertNothingErased() {
        verifyNoInteractions(this.anonymiser);
        verify(this.jdbcTemplate, never()).update(contains("UPDATE m_privacy_erasure"), any(Object[].class));
        verifyNoInteractions(this.accessLog);
    }

    // ---- approve

    @Test
    void approvalByAnotherUserAnonymisesTheCustomerAndRecordsIt() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);
        anonymiserErases();
        when(this.engine.isConfigured()).thenReturn(true);

        final CommandProcessingResult result = this.service.approve(ERASURE_ID, command("{\"note\":\"Checked with compliance\"}"));

        final InOrder order = inOrder(this.accessService, this.blockService, this.anonymiser, this.jdbcTemplate);
        order.verify(this.jdbcTemplate).queryForList(contains(LOCK_ERASURE), eq(ERASURE_ID));
        order.verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        order.verify(this.blockService).blocks(this.client, true);
        order.verify(this.anonymiser).anonymise(CLIENT_ID);
        order.verify(this.jdbcTemplate).update(contains("UPDATE m_privacy_erasure SET status = ?, approved_by = ?"), any(Object[].class));

        final Object[] args = updateArgs("UPDATE m_privacy_erasure SET status = ?, approved_by = ?");
        assertThat(args[0]).isEqualTo(ErasureConstants.STATUS_ERASED);
        assertThat(args[1]).isEqualTo(APPROVER_ID);
        assertThat(args[3]).isEqualTo("Checked with compliance");
        assertThat(JsonParser.parseString((String) args[5]).getAsJsonObject().get("fraudEngine").getAsString())
                .isEqualTo(ErasureConstants.SCRUB_PENDING);
        assertThat(args[6]).isEqualTo(ErasureConstants.SCRUB_PENDING);
        assertThat(args[7]).isEqualTo(ERASURE_ID);

        assertThat(result.getResourceId()).isEqualTo(ERASURE_ID);
        assertThat(result.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(result.getChanges()).containsEntry("status", ErasureConstants.STATUS_ERASED);
        final ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(this.accessLog).record(eq(APPROVER_ID), eq(CLIENT_ID), eq(PrivacyItem.ERASURE), detail.capture(), eq(false), any(), any());
        assertThat(detail.getValue()).contains("request 31").contains("Checked with compliance");
    }

    @Test
    void approvalWithoutAFraudEngineMarksTheScrubNotConfigured() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);
        anonymiserErases();

        this.service.approve(ERASURE_ID, command(null));

        final Object[] args = updateArgs("UPDATE m_privacy_erasure SET status = ?, approved_by = ?");
        assertThat(args[3]).isNull();
        assertThat(args[6]).isEqualTo(ErasureConstants.SCRUB_NOT_CONFIGURED);
    }

    @Test
    void theRequesterCannotApproveTheirOwnRequest() {
        erasure(ErasureConstants.STATUS_REQUESTED, APPROVER_ID);

        final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.approve(ERASURE_ID, command("{}")));

        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.privacy.erasure.same.user");
        assertNothingErased();
    }

    @Test
    void unknownRequestCannotBeApproved() {
        when(this.jdbcTemplate.queryForList(contains(LOCK_ERASURE), eq(ERASURE_ID))).thenReturn(List.of());

        assertThrows(ErasureNotFoundException.class, () -> this.service.approve(ERASURE_ID, command("{}")));

        assertNothingErased();
    }

    @Test
    void onlyARequestedErasureCanBeApproved() {
        for (String status : List.of(ErasureConstants.STATUS_QUEUED, ErasureConstants.STATUS_ERASED, ErasureConstants.STATUS_REJECTED)) {
            erasure(status, REQUESTER_ID);

            final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                    () -> this.service.approve(ERASURE_ID, command("{}")));

            assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.privacy.erasure.not.requested");
            assertThat(refused.getDefaultUserMessage()).endsWith("This one is " + status.toLowerCase() + ".");
        }
        assertNothingErased();
    }

    @Test
    void customerOutsideTheApproversOfficesCannotBeErased() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);
        doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(this.user, CLIENT_ID);

        assertThrows(ClientNotFoundException.class, () -> this.service.approve(ERASURE_ID, command("{}")));

        assertNothingErased();
        verify(this.blockService, never()).blocks(any(), anyBoolean());
    }

    @Test
    void aBlockFoundAtApprovalStopsTheErasure() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);
        when(this.blockService.blocks(this.client, true))
                .thenReturn(List.of(new ErasureBlock("LEGAL_HOLD", "A legal hold is in force on the customer's data.")));

        final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.approve(ERASURE_ID, command("{}")));

        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.privacy.erasure.blocked");
        assertThat(refused.getDefaultUserMessage())
                .isEqualTo("The customer's data cannot be erased: A legal hold is in force on the customer's data.");
        assertNothingErased();
    }

    @Test
    void everyBlockIsListedWhenThereAreSeveral() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);
        when(this.blockService.blocks(this.client, true))
                .thenReturn(List.of(new ErasureBlock("OPEN_ACCOUNTS", "The customer has 2 open accounts."),
                        new ErasureBlock("FIA_REPORT", "The customer was reported to the FIA in 2020; the report is kept until 2030.")));

        final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.approve(ERASURE_ID, command("{}")));

        assertThat(refused.getDefaultUserMessage()).isEqualTo("The customer's data cannot be erased:\n- The customer has 2 open accounts."
                + "\n- The customer was reported to the FIA in 2020; the report is kept until 2030.");
        assertNothingErased();
    }

    @Test
    void approvalNoteLongerThanTheLimitIsRefused() {
        final String note = "x".repeat(ErasureConstants.TEXT_MAX_LENGTH + 1);

        assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.approve(ERASURE_ID, command("{\"note\":\"" + note + "\"}")));

        verifyNoInteractions(this.jdbcTemplate);
        assertNothingErased();
    }

    @Test
    void approvalWithAnUnknownParameterIsRefused() {
        assertThrows(UnsupportedParameterException.class, () -> this.service.approve(ERASURE_ID, command("{\"force\":true}")));

        verifyNoInteractions(this.jdbcTemplate);
        assertNothingErased();
    }

    // ---- reject

    @Test
    void rejectionRecordsTheReasonAndErasesNothing() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);

        final CommandProcessingResult result = this.service.reject(ERASURE_ID, command("{\"reason\":\"  Customer reopened a loan  \"}"));

        final Object[] args = updateArgs("UPDATE m_privacy_erasure SET status = ?, rejected_by = ?");
        assertThat(args[0]).isEqualTo(ErasureConstants.STATUS_REJECTED);
        assertThat(args[1]).isEqualTo(APPROVER_ID);
        assertThat(args[3]).isEqualTo("Customer reopened a loan");
        assertThat(args[4]).isEqualTo(ERASURE_ID);
        assertThat(result.getChanges()).containsEntry("status", ErasureConstants.STATUS_REJECTED);
        verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        verifyNoInteractions(this.anonymiser, this.blockService);
        verify(this.accessLog).record(eq(APPROVER_ID), eq(CLIENT_ID), eq(PrivacyItem.ERASURE), contains("rejected"), eq(false), any(),
                any());
    }

    @Test
    void theRequesterMayRejectTheirOwnRequest() {
        erasure(ErasureConstants.STATUS_REQUESTED, APPROVER_ID);

        this.service.reject(ERASURE_ID, command("{\"reason\":\"Raised by mistake\"}"));

        assertThat(updateArgs("UPDATE m_privacy_erasure SET status = ?, rejected_by = ?")[0]).isEqualTo(ErasureConstants.STATUS_REJECTED);
    }

    @Test
    void rejectionNeedsAReason() {
        assertThrows(PlatformApiDataValidationException.class, () -> this.service.reject(ERASURE_ID, command("{\"reason\":\"   \"}")));

        verifyNoInteractions(this.jdbcTemplate);
    }

    @Test
    void onlyARequestedErasureCanBeRejected() {
        erasure(ErasureConstants.STATUS_ERASED, REQUESTER_ID);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.reject(ERASURE_ID, command("{\"reason\":\"Too late\"}")));

        verify(this.jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void customerOutsideTheUsersOfficesCannotHaveTheirRequestRejected() {
        erasure(ErasureConstants.STATUS_REQUESTED, REQUESTER_ID);
        doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(this.user, CLIENT_ID);

        assertThrows(ClientNotFoundException.class, () -> this.service.reject(ERASURE_ID, command("{\"reason\":\"No\"}")));

        verify(this.jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    // ---- legal hold

    private void currentHolds(final Long... ids) {
        when(this.jdbcTemplate.queryForList(contains(LOCK_HOLDS), eq(Long.class), eq(CLIENT_ID))).thenReturn(List.of(ids));
    }

    @Test
    void legalHoldIsPlacedWithItsReason() {
        currentHolds();
        when(this.jdbcTemplate.queryForObject(contains("SELECT MAX(id) FROM m_privacy_legal_hold"), eq(Long.class), eq(CLIENT_ID)))
                .thenReturn(55L);

        final CommandProcessingResult result = this.service.setLegalHold(CLIENT_ID,
                command("{\"active\":true,\"reason\":\"Court order 12/2026\"}"));

        final Object[] args = updateArgs("INSERT INTO m_privacy_legal_hold");
        assertThat(args[0]).isEqualTo(CLIENT_ID);
        assertThat(args[1]).isEqualTo("Court order 12/2026");
        assertThat(args[2]).isEqualTo(APPROVER_ID);
        assertThat(result.getResourceId()).isEqualTo(55L);
        assertThat(result.getChanges()).containsEntry("active", true).containsEntry("reason", "Court order 12/2026");
        final InOrder order = inOrder(this.accessService, this.jdbcTemplate);
        order.verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        order.verify(this.jdbcTemplate).queryForList(contains(LOCK_HOLDS + " ORDER BY id FOR UPDATE"), eq(Long.class), eq(CLIENT_ID));
    }

    @Test
    void secondLegalHoldIsRefused() {
        currentHolds(55L);

        final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.setLegalHold(CLIENT_ID, command("{\"active\":true,\"reason\":\"Another order\"}")));

        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.privacy.legalhold.exists");
        verify(this.jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void legalHoldIsReleasedWithItsReason() {
        currentHolds(55L);

        final CommandProcessingResult result = this.service.setLegalHold(CLIENT_ID,
                command("{\"active\":false,\"reason\":\"Case closed\"}"));

        final Object[] args = updateArgs("UPDATE m_privacy_legal_hold SET released_by = ?");
        assertThat(args[0]).isEqualTo(APPROVER_ID);
        assertThat(args[2]).isEqualTo("Case closed");
        assertThat(args[3]).isEqualTo(CLIENT_ID);
        assertThat(result.getResourceId()).isEqualTo(55L);
        assertThat(result.getChanges()).containsEntry("active", false);
    }

    @Test
    void releasingWithoutAHoldIsRefused() {
        currentHolds();

        final GeneralPlatformDomainRuleException refused = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.setLegalHold(CLIENT_ID, command("{\"active\":false,\"reason\":\"Case closed\"}")));

        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.privacy.legalhold.none");
        verify(this.jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void legalHoldNeedsActive() {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.setLegalHold(CLIENT_ID, command("{\"reason\":\"Court order\"}")));

        assertThat(refused.getErrors().get(0).getParameterName()).isEqualTo(ErasureConstants.ACTIVE_PARAM);
        verifyNoInteractions(this.jdbcTemplate, this.accessService);
    }

    @Test
    void legalHoldNeedsAReason() {
        assertThrows(PlatformApiDataValidationException.class, () -> this.service.setLegalHold(CLIENT_ID, command("{\"active\":true}")));
        assertThrows(PlatformApiDataValidationException.class, () -> this.service.setLegalHold(CLIENT_ID, command(null)));

        verifyNoInteractions(this.jdbcTemplate, this.accessService);
    }

    @Test
    void legalHoldOnACustomerOutsideTheUsersOfficesIsRefused() {
        doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(this.user, CLIENT_ID);

        assertThrows(ClientNotFoundException.class,
                () -> this.service.setLegalHold(CLIENT_ID, command("{\"active\":true,\"reason\":\"Court order\"}")));

        verifyNoInteractions(this.jdbcTemplate);
    }

    @Test
    void legalHoldOnAnUnknownCustomerIsRefused() {
        when(this.blockService.client(CLIENT_ID)).thenThrow(new ClientNotFoundException(CLIENT_ID));

        assertThrows(ClientNotFoundException.class,
                () -> this.service.setLegalHold(CLIENT_ID, command("{\"active\":true,\"reason\":\"Court order\"}")));

        verifyNoInteractions(this.jdbcTemplate);
    }

}
