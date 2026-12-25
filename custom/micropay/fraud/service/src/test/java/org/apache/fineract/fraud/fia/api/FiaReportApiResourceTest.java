/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.service.FiaReportReadService;
import org.apache.fineract.fraud.fia.service.FiaReportRepository;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FiaReportApiResourceTest {

    private final AppUser user = mock(AppUser.class);
    private final FiaReportReadService readService = mock(FiaReportReadService.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private FiaReportApiResource underTest;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        FraudDatabase.signIn();
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(user.getId()).thenReturn(7L);
        underTest = new FiaReportApiResource(context, readService, mock(DefaultToApiJsonSerializer.class), commands);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theListTakesItsFiltersAndKeepsThePageSmall() {
        underTest.list("str", "draft,Approved", true, 5L, "x", "due", -3, 5000);
        final ArgumentCaptor<FiaReportRepository.ListFilter> filter = ArgumentCaptor.forClass(FiaReportRepository.ListFilter.class);
        verify(readService).list(filter.capture());
        assertThat(filter.getValue().type()).isEqualTo(FiaReportType.STR);
        assertThat(filter.getValue().statuses()).containsExactly(FiaReportStatus.DRAFT, FiaReportStatus.APPROVED);
        assertThat(filter.getValue().offset()).isZero();
        assertThat(filter.getValue().limit()).isEqualTo(200);

        assertThatThrownBy(() -> underTest.list("SAR", null, null, null, null, null, null, null))
                .isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.list(null, "LOST", null, null, null, null, null, null))
                .isInstanceOf(UnrecognizedQueryParamException.class);
    }

    @Test
    void readingNeedsThePermission() {
        doThrow(new NoAuthorizationException("no")).when(user).validateHasReadPermission("FIAREPORT");
        assertThatThrownBy(() -> underTest.list(null, null, null, null, null, null, null, null))
                .isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.retrieve(1L)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.candidates(1L, null, null)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.party(1L)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.reportsForAlert(1L)).isInstanceOf(NoAuthorizationException.class);
        doThrow(new NoAuthorizationException("no")).when(user).validateHasPermissionTo("EXPORT_FIAREPORT");
        assertThatThrownBy(() -> underTest.export(1L, "csv")).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void readsAreHandedOnWithTheirDates() {
        underTest.retrieve(3L);
        verify(readService).retrieve(3L, 7L);
        underTest.candidates(5L, " 2026-11-01 ", "");
        verify(readService).candidates(5L, LocalDate.of(2026, 11, 1), null);
        underTest.party(5L);
        verify(readService).party(5L);
        underTest.reportsForAlert(9L);
        verify(readService).reportsForAlert(9L);

        assertThatThrownBy(() -> underTest.candidates(5L, "01/11/2026", null)).isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> underTest.candidates(null, null, null)).isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> underTest.party(null)).isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void aDownloadIsNamedAfterItsReport() {
        when(readService.export(3L, "CSV", 7L)).thenReturn(new FiaReportReadService.Export("STR-1.csv", "text/csv", new byte[] { 1 }));
        final Response response = underTest.export(3L, "CSV");
        assertThat(response.getHeaderString("Content-Disposition")).isEqualTo("attachment; filename=\"STR-1.csv\"");
        assertThatThrownBy(() -> underTest.export(3L, "pdf")).isInstanceOf(UnrecognizedQueryParamException.class);
    }

    @Test
    void everyChangeIsLoggedAsACommandWithItsOwnPermission() {
        underTest.create("{\"a\": 1}");
        underTest.update(3L, "{}");
        underTest.delete(3L);
        for (String command : new String[] { "submit", "approve", "reject", "markSubmitted", "exclude" }) {
            underTest.act(3L, command, " ");
        }
        underTest.runLctr(null);

        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands, org.mockito.Mockito.times(9)).logCommandSource(sent.capture());
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getTaskPermissionName).containsExactly("CREATE_FIAREPORT",
                "UPDATE_FIAREPORT", "DELETE_FIAREPORT", "SUBMIT_FIAREPORT", "APPROVE_FIAREPORT", "REJECT_FIAREPORT",
                "MARKSUBMITTED_FIAREPORT", "EXCLUDE_FIAREPORT", "RUN_FIALCTR");
        assertThat(sent.getAllValues().get(3).getJson()).isEqualTo("{}");
        assertThat(sent.getAllValues().get(3).getEntityId()).isEqualTo(3L);

        assertThatThrownBy(() -> underTest.act(3L, "burn", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.act(3L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        verify(commands, org.mockito.Mockito.times(9)).logCommandSource(any());
    }
}
