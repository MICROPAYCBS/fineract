/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.privacy.consent.ClientConsentService;
import com.micropay.fineract.privacy.export.ClientPersonalDataExportService;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService.Filter;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacyRevealService;
import java.time.LocalDate;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.exception.RollbackTransactionNotApprovedException;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The privacy endpoints: which command each request becomes, and how the access log's filters are read. */
@ExtendWith(MockitoExtension.class)
class PrivacyApiResourceTest {

    private static final long CLIENT_ID = 21L;
    private static final long USER_ID = 7L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private PrivacyRevealService revealService;
    @Mock
    private PrivacyAccessService accessService;
    @Mock
    private PrivacyAccessLogService accessLog;
    @Mock
    private ClientConsentService consentService;
    @Mock
    private ClientPersonalDataExportService exportService;
    @Mock
    private DefaultToApiJsonSerializer<Object> serializer;
    @Mock
    private PortfolioCommandSourceWritePlatformService commands;
    @Mock
    private AppUser user;

    private PrivacyApiResource resource;

    @BeforeEach
    void setUp() {
        this.resource = new PrivacyApiResource(this.context, this.revealService, this.accessService, this.accessLog, this.consentService,
                this.exportService, new FromJsonHelper(), this.serializer, this.commands);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
    }

    private CommandWrapper logged() {
        final ArgumentCaptor<CommandWrapper> wrapper = ArgumentCaptor.captor();
        verify(this.commands).logCommandSource(wrapper.capture());
        return wrapper.getValue();
    }

    private Filter filter() {
        final ArgumentCaptor<Filter> filter = ArgumentCaptor.captor();
        verify(this.accessLog).list(filter.capture());
        return filter.getValue();
    }

    // ---- reveal and consent

    @Test
    void aRevealIsACommandOnTheClient() {
        this.resource.act(CLIENT_ID, "reveal", "{\"reason\":\"Customer at the desk\"}");

        final CommandWrapper wrapper = logged();
        assertThat(wrapper.getTaskPermissionName()).isEqualTo("REVEAL_CLIENTPII");
        assertThat(wrapper.getEntityId()).isEqualTo(CLIENT_ID);
        assertThat(wrapper.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(wrapper.getJson()).isEqualTo("{\"reason\":\"Customer at the desk\"}");
    }

    @Test
    void consentIsGivenUnlessWithdrawIsAsked() {
        this.resource.recordConsent(CLIENT_ID, null, " ");
        this.resource.recordConsent(CLIENT_ID, "give", "{}");
        this.resource.recordConsent(CLIENT_ID, "Withdraw", "{}");

        final ArgumentCaptor<CommandWrapper> wrappers = ArgumentCaptor.captor();
        verify(this.commands, times(3)).logCommandSource(wrappers.capture());
        assertThat(wrappers.getAllValues()).extracting(CommandWrapper::getTaskPermissionName).containsExactly("CREATE_CLIENTCONSENT",
                "CREATE_CLIENTCONSENT", "WITHDRAW_CLIENTCONSENT");
        assertThat(wrappers.getAllValues()).extracting(CommandWrapper::getJson).containsOnly("{}");
    }

    @Test
    void unknownCommandsAreRefused() {
        assertThrows(UnrecognizedQueryParamException.class, () -> this.resource.act(CLIENT_ID, null, "{}"));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.resource.act(CLIENT_ID, "hide", "{}"));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.resource.recordConsent(CLIENT_ID, "delete", "{}"));
        verifyNoInteractions(this.commands);
    }

    // ---- export

    @Test
    void theDataIsReadOnlyAfterTheExportIsLogged() {
        this.resource.exportPersonalData(CLIENT_ID, "{\"reason\":\"Customer request\"}");

        final InOrder order = inOrder(this.exportService, this.commands);
        order.verify(this.exportService).requireCanExport(this.user, CLIENT_ID);
        order.verify(this.commands).logCommandSource(any(CommandWrapper.class));
        order.verify(this.exportService).export(CLIENT_ID, this.user);
        assertThat(logged().getTaskPermissionName()).isEqualTo("EXPORT_CLIENTPERSONALDATA");
    }

    @Test
    void aUserWhoMayNotExportLeavesNoCommand() {
        doThrow(new NoAuthorizationException("no")).when(this.exportService).requireCanExport(this.user, CLIENT_ID);

        assertThrows(NoAuthorizationException.class, () -> this.resource.exportPersonalData(CLIENT_ID, "{}"));

        verifyNoInteractions(this.commands);
        verify(this.exportService, never()).export(anyLong(), any());
    }

    /** Should someone put the export under maker-checker, the data must not be handed over before approval. */
    @Test
    void anExportThatWaitsForApprovalReturnsNoData() {
        when(this.commands.logCommandSource(any(CommandWrapper.class)))
                .thenThrow(new RollbackTransactionNotApprovedException(900L, CLIENT_ID));

        assertThrows(RollbackTransactionNotApprovedException.class,
                () -> this.resource.exportPersonalData(CLIENT_ID, "{\"reason\":\"Customer request\"}"));

        verify(this.exportService, never()).export(anyLong(), any());
    }

    // ---- access log

    @Test
    void theAccessLogNeedsItsPermission() {
        doThrow(new NoAuthorizationException("no")).when(this.user).validateHasReadPermission("PRIVACYACCESSLOG");

        assertThrows(NoAuthorizationException.class, () -> this.resource.accessLog(null, null, null, null, null, null, null));

        verifyNoInteractions(this.accessLog);
    }

    @Test
    void theAccessLogStartsWithFiftyRows() {
        this.resource.accessLog(null, null, " ", "", null, null, null);

        assertThat(filter()).isEqualTo(new Filter(null, null, null, null, null, 0, 50));
    }

    @Test
    void theAccessLogsFiltersAreReadAndItsPageIsLimited() {
        this.resource.accessLog(CLIENT_ID, USER_ID, " reveal ", "2026-12-01", " 2026-12-23 ", -5, 100_000);

        assertThat(filter())
                .isEqualTo(new Filter(CLIENT_ID, USER_ID, "REVEAL", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 23), 0, 500));
    }

    @Test
    void wrongAccessLogFiltersAreRefused() {
        assertThrows(UnrecognizedQueryParamException.class, () -> this.resource.accessLog(null, null, "SALARY", null, null, null, null));
        final PlatformApiDataValidationException invalid = assertThrows(PlatformApiDataValidationException.class,
                () -> this.resource.accessLog(null, null, null, null, "23/12/2026", null, null));

        assertThat(invalid.getErrors()).extracting("parameterName").containsExactly("toDate");
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void anExportFromTheStaffAppIsLoggedWithItsRows() {
        when(this.accessService.seesAllPersonalData(this.user)).thenReturn(false, true);

        this.resource.logExport("{\"what\":\"Clients CSV\",\"rows\":120}", "10.0.0.5, 10.0.0.1");
        this.resource.logExport("{\"what\":\"Client PDF\",\"rows\":1,\"clientId\":21}", "10.0.0.5");

        verify(this.accessLog).record(USER_ID, null, PrivacyItem.EXPORT, "Clients CSV (120 rows)", true, "10.0.0.5", null);
        verify(this.accessLog).record(USER_ID, CLIENT_ID, PrivacyItem.EXPORT, "Client PDF (1 row)", false, "10.0.0.5", null);
    }

    @Test
    void anExportFromTheStaffAppMustSayWhatItWas() {
        assertThrows(PlatformApiDataValidationException.class, () -> this.resource.logExport(null, null));
        assertThrows(PlatformApiDataValidationException.class, () -> this.resource.logExport("[]", null));
        assertThrows(PlatformApiDataValidationException.class, () -> this.resource.logExport("{\"what\":\" \"}", null));
        verifyNoInteractions(this.accessLog);
    }
}
