/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glenquiry.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.UriInfo;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.api.ApiRequestParameterHelper;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountEnquiryData;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountEnquiryRequest;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountLedgerData;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountLedgerRequest;
import org.apache.fineract.portfolio.accounting.glenquiry.service.GlAccountEnquiryReadPlatformService;
import org.apache.fineract.portfolio.accounting.glenquiry.service.GlAccountLedgerReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GlAccountEnquiryAndLedgerApiResourceTest {

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private AppUser user;
    @Mock
    private GlAccountEnquiryReadPlatformService enquiryService;
    @Mock
    private GlAccountLedgerReadPlatformService ledgerService;
    @Mock
    private DefaultToApiJsonSerializer<GlAccountEnquiryData> enquirySerializer;
    @Mock
    private DefaultToApiJsonSerializer<GlAccountLedgerData> ledgerSerializer;
    @Mock
    private ApiRequestParameterHelper parameterHelper;
    @Mock
    private UriInfo uriInfo;

    private GlAccountEnquiryApiResource enquiry;
    private GlAccountLedgerApiResource ledger;

    @BeforeEach
    void setUp() {
        enquiry = new GlAccountEnquiryApiResource(context, enquiryService, enquirySerializer, parameterHelper);
        ledger = new GlAccountLedgerApiResource(context, ledgerService, ledgerSerializer, parameterHelper);
        lenient().when(context.authenticatedUser()).thenReturn(user);
    }

    @Test
    void bothNeedPermissionToReadGlAccounts() {
        doThrow(new NoAuthorizationException("no")).when(user).validateHasReadPermission("GLACCOUNT");

        assertThatThrownBy(() -> enquire("2026-05-31")).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> retrieveLedger("2026-07-01", "2026-07-16")).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(enquiryService, ledgerService);
    }

    @Test
    void theEnquiryPassesEveryFilterOn() {
        final List<GlAccountEnquiryData> rows = List.of(GlAccountEnquiryData.builder().glAccountId(15L).build());
        final ArgumentCaptor<GlAccountEnquiryRequest> request = ArgumentCaptor.forClass(GlAccountEnquiryRequest.class);
        when(enquiryService.enquire(request.capture())).thenReturn(rows);
        when(enquirySerializer.serialize(any(), eq(rows), anySet())).thenReturn("rows");

        assertThat(enquire(" 2026-05-31 ")).isEqualTo("rows");

        assertThat(request.getValue()).usingRecursiveComparison()
                .isEqualTo(GlAccountEnquiryRequest.builder().glPrefix("1").ledgerNumber("001").officeId(2L).departmentId(3L)
                        .currencyCode("UGX").disabled(true).description("cash").excludeZeroBalance(false)
                        .asOfDate(LocalDate.of(2026, 5, 31)).type(1).build());
    }

    @Test
    void theEnquiryLeavesAMissingDateToTheService() {
        enquire(null);
        enquire(" ");

        final ArgumentCaptor<GlAccountEnquiryRequest> requests = ArgumentCaptor.forClass(GlAccountEnquiryRequest.class);
        verify(enquiryService, times(2)).enquire(requests.capture());
        assertThat(requests.getAllValues()).extracting(GlAccountEnquiryRequest::getAsOfDate).containsOnlyNulls();
    }

    @Test
    void theLedgerPassesTheAccountAndPeriodOn() {
        final GlAccountLedgerData data = GlAccountLedgerData.builder().glAccountId(15L).build();
        final ArgumentCaptor<GlAccountLedgerRequest> request = ArgumentCaptor.forClass(GlAccountLedgerRequest.class);
        when(ledgerService.retrieveLedger(request.capture())).thenReturn(data);
        when(ledgerSerializer.serialize(any(), eq(data), anySet())).thenReturn("ledger");

        assertThat(retrieveLedger("2026-07-01", " ")).isEqualTo("ledger");

        assertThat(request.getValue()).usingRecursiveComparison().isEqualTo(GlAccountLedgerRequest.builder().glAccountId(15L)
                .startDate(LocalDate.of(2026, 7, 1)).officeId(2L).currencyCode("UGX").departmentId(3L).build());
    }

    @Test
    void aBadDateIsReportedAgainstItsOwnParameter() {
        assertBadDate("asOfDate", () -> enquire("31/05/2026"));
        assertBadDate("startDate", () -> retrieveLedger("2026-02-30", "2026-07-16"));
        assertBadDate("endDate", () -> retrieveLedger("2026-07-01", "soon"));
    }

    private static void assertBadDate(final String parameter, final ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                ex -> assertThat(ex.getErrors()).singleElement().satisfies(error -> {
                    assertThat(error.getParameterName()).isEqualTo(parameter);
                    assertThat(error.getUserMessageGlobalisationCode()).contains("invalid.date.format");
                }));
    }

    private String enquire(final String asOfDate) {
        return enquiry.enquire(uriInfo, "1", "001", 2L, 3L, "UGX", true, "cash", false, asOfDate, 1);
    }

    private String retrieveLedger(final String startDate, final String endDate) {
        return ledger.retrieveLedger(uriInfo, 15L, startDate, endDate, 2L, "UGX", 3L);
    }
}
