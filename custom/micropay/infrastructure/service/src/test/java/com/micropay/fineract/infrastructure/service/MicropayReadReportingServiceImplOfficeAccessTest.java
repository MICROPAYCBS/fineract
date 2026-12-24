/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.infrastructure.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.service.GenericDataService;
import org.apache.fineract.infrastructure.report.service.ReportParameterTypeResolver;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlInjectionPreventerService;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;

@ExtendWith(MockitoExtension.class)
class MicropayReadReportingServiceImplOfficeAccessTest {

    private static final String REPORT = "Branch Report";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private GenericDataService genericDataService;
    @Mock
    private SqlInjectionPreventerService sqlInjectionPreventerService;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private FineractProperties fineractProperties;
    @Mock
    private ReportParameterTypeResolver parameterTypes;
    @Mock
    private AppUser user;
    @Mock
    private Office userOffice;

    private MicropayReadReportingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MicropayReadReportingServiceImpl(jdbcTemplate, context, genericDataService, sqlInjectionPreventerService,
                sqlGenerator, fineractProperties, parameterTypes);
        reportSql("select * from m_client where office_id = ${officeId}");
        lenient().when(sqlInjectionPreventerService.quoteIdentifier(anyString())).thenAnswer(call -> call.getArgument(0));
        lenient().when(parameterTypes.loadParamFormatTypes(REPORT)).thenReturn(Map.of("officeId", "number"));
        lenient().when(parameterTypes.loadParamDefaults(REPORT)).thenReturn(Map.of("officeId", "1"));
        lenient().when(context.authenticatedUser()).thenReturn(user);
        lenient().when(user.getId()).thenReturn(5L);
        lenient().when(user.getOffice()).thenReturn(userOffice);
        lenient().when(sqlGenerator.currentBusinessDate()).thenReturn("'2024-01-01'");
        lenient().when(sqlGenerator.currentTenantDateTime()).thenReturn("'2024-01-01 00:00:00'");
        lenient().when(genericDataService.wrapSQL(anyString())).thenAnswer(call -> call.getArgument(0));
        lenient().when(genericDataService.replace(anyString(), anyString(), anyString())).thenAnswer(call -> call.getArgument(0));
        final GenericResultsetData result = mock(GenericResultsetData.class);
        lenient().when(genericDataService.fillGenericResultSet(anyString(), any(Object[].class))).thenReturn(result);
        office(2, ".2.");
        office(3, ".2.3.");
        office(4, ".4.");
        office(20, ".20.");
        office(1, ".");
    }

    @ParameterizedTest
    @ValueSource(strings = { "2", "3" })
    void aBranchUserRunsReportsForTheOwnOfficeAndThoseUnderIt(final String officeId) {
        userAt(2L, ".2.");

        run(Map.of("${officeId}", officeId));

        assertThat(boundValues()).containsExactly(Long.valueOf(officeId));
    }

    @ParameterizedTest
    @ValueSource(strings = { "1", "4", "20", "-1", "99", "", "abc", "2 or 1=1" })
    void aBranchUserIsRefusedEveryOtherOffice(final String officeId) {
        userAt(2L, ".2.");

        assertThatThrownBy(() -> run(Map.of("${officeId}", officeId))).isInstanceOf(NoAuthorizationException.class);

        verify(genericDataService, never()).fillGenericResultSet(anyString(), any(Object[].class));
    }

    @Test
    void anOfficeLeftOutMeansTheOfficeOfTheUser() {
        userAt(2L, ".2.");

        run(Map.of());

        assertThat(boundValues()).containsExactly(2L);
    }

    @ParameterizedTest
    @ValueSource(strings = { "1", "4", "-1" })
    void headOfficeRunsReportsForAnyOffice(final String officeId) {
        userAt(1L, ".");

        run(Map.of("${officeId}", officeId));

        assertThat(boundValues()).containsExactly(Long.valueOf(officeId));
    }

    @Test
    void aReportWithoutAnOfficeStillRunsForABranchUser() {
        userAt(2L, ".2.");
        reportSql("select * from m_fund");
        lenient().when(parameterTypes.loadParamDefaults(REPORT)).thenReturn(Map.of());

        run(Map.of());

        assertThat(boundValues()).isEmpty();
    }

    @Test
    void theCsvExportIsRefusedToo() {
        userAt(2L, ".2.");

        assertThatThrownBy(() -> service.retrieveReportCSV(REPORT, "report", Map.of("${officeId}", "4")).write(null))
                .isInstanceOf(NoAuthorizationException.class);
    }

    private void run(final Map<String, String> params) {
        service.retrieveGenericResultset(REPORT, "report", params);
    }

    private Object[] boundValues() {
        final ArgumentCaptor<Object[]> bound = ArgumentCaptor.forClass(Object[].class);
        verify(genericDataService).fillGenericResultSet(anyString(), bound.capture());
        return bound.getValue();
    }

    private void userAt(final Long officeId, final String hierarchy) {
        lenient().when(userOffice.getId()).thenReturn(officeId);
        lenient().when(userOffice.getHierarchy()).thenReturn(hierarchy);
    }

    private void office(final int id, final String hierarchy) {
        lenient().when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(new BigDecimal(id)))).thenReturn(List.of(hierarchy));
    }

    private void reportSql(final String sql) {
        final SqlRowSet row = mock(SqlRowSet.class);
        lenient().when(row.next()).thenReturn(true);
        lenient().when(row.getString("the_sql")).thenReturn(sql);
        lenient().when(jdbcTemplate.queryForRowSet(anyString(), eq(REPORT))).thenReturn(row);
    }
}
