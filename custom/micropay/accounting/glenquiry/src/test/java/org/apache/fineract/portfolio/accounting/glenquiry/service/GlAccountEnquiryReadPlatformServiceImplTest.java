/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glenquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountEnquiryData;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountEnquiryRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GlAccountEnquiryReadPlatformServiceImplTest {

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private GlAccountEnquiryDataValidator dataValidator;

    @InjectMocks
    private GlAccountEnquiryReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kampala", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 7, 19))));
        doNothing().when(this.dataValidator).validate(any());
        when(this.context.officeHierarchy()).thenReturn(".3.");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void enquireValidatesAndAppliesFiltersToHybridQuery() {
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any(), any()))
                .thenReturn(LocalDate.of(2026, 7, 18));
        when(this.jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(Collections.emptyList());

        final GlAccountEnquiryRequest request = GlAccountEnquiryRequest.builder() //
                .glPrefix("1") //
                .ledgerNumber("0001") //
                .officeId(1L) //
                .departmentId(2L) //
                .currencyCode("UGX") //
                .disabled(false) //
                .description(" Cash ") //
                .excludeZeroBalance(true) //
                .build();

        final List<GlAccountEnquiryData> results = this.service.enquire(request);

        verify(this.dataValidator).validate(request);
        assertThat(results).isEmpty();

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), paramsCaptor.capture());

        final String sql = sqlCaptor.getValue();
        assertThat(sql).contains("m_gl_balance_snapshot");
        assertThat(sql).contains("acc_gl_journal_entry");
        assertThat(sql).contains("LEFT JOIN acc_gl_account parent ON parent.id = aga.parent_id");
        assertThat(sql).contains("parent.id AS parentGlAccountId");
        assertThat(sql).contains("parent.gl_code AS parentGlCode");
        assertThat(sql).contains("parent.name AS parentGlAccountName");
        assertThat(sql).contains("m_department");
        assertThat(sql).contains("COALESCE(department_id, 0)");
        assertThat(sql).contains("aga.gl_code LIKE ?");
        assertThat(sql).contains("balances.office_id = ?");
        assertThat(sql).contains("balances.department_id = ?");
        assertThat(sql).contains("balances.currency_code = ?");
        assertThat(sql).contains("aga.disabled = ?");
        assertThat(sql).contains("LOWER(aga.name) LIKE ? OR LOWER(COALESCE(aga.description, '')) LIKE ?");
        assertThat(sql).contains("COALESCE(balances.signed_net, 0) <> 0");

        final Object[] params = paramsCaptor.getValue();
        assertThat(params).contains(Date.valueOf(LocalDate.of(2026, 7, 18)));
        assertThat(params).contains(Date.valueOf(LocalDate.of(2026, 7, 19)));
        assertThat(params).contains("DAILY");
        assertThat(params).contains("1%");
        assertThat(params).contains("%0001%");
        assertThat(params).contains(1L);
        assertThat(params).contains(2L);
        assertThat(params).contains("UGX");
        assertThat(params).contains(false);
        assertThat(params).contains("%cash%");
    }

    @Test
    void enquireExcludesZeroBalanceByDefaultWhenParamOmitted() {
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any(), any()))
                .thenReturn(LocalDate.of(2026, 7, 18));
        when(this.jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(Collections.emptyList());

        this.service.enquire(GlAccountEnquiryRequest.builder().officeId(1L).build());

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(this.jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any(Object[].class));
        assertThat(sqlCaptor.getValue()).contains("COALESCE(balances.signed_net, 0) <> 0");
    }

    @Test
    void enquireIncludesZeroBalanceWhenExcludeFalse() {
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any(), any()))
                .thenReturn(LocalDate.of(2026, 7, 18));
        when(this.jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(Collections.emptyList());

        this.service.enquire(GlAccountEnquiryRequest.builder().officeId(1L).excludeZeroBalance(false).build());

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(this.jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any(Object[].class));
        assertThat(sqlCaptor.getValue()).doesNotContain("COALESCE(balances.signed_net, 0) <> 0");
        assertThat(sqlCaptor.getValue()).doesNotContain("COALESCE(balances.signed_net, 0) = 0");
    }

    @Test
    void enquireWithoutSnapshotUsesFullJournalDeltaThroughBusinessDate() {
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any(), any())).thenReturn(null);
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any())).thenReturn(null);
        when(this.jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(Collections.emptyList());

        this.service.enquire(GlAccountEnquiryRequest.builder().glPrefix("2").build());

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), paramsCaptor.capture());

        assertThat(sqlCaptor.getValue()).contains("AND 1 = 0");
        assertThat(paramsCaptor.getValue()).contains(Date.valueOf(LocalDate.of(2026, 7, 19)));
        assertThat(paramsCaptor.getValue()).doesNotContain("DAILY", "MONTHLY");
    }

    @Test
    void enquireUsesRequestedAsOfDateAndAccountType() {
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any(), any())).thenReturn(null);
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any(), any())).thenReturn(null);
        when(this.jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(Collections.emptyList());

        this.service.enquire(GlAccountEnquiryRequest.builder().officeId(1L).asOfDate(LocalDate.of(2026, 5, 31)).type(4).build());

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), paramsCaptor.capture());

        assertThat(sqlCaptor.getValue()).contains("aga.classification_enum = ?");
        assertThat(paramsCaptor.getValue()).contains(Date.valueOf(LocalDate.of(2026, 5, 31)));
        assertThat(paramsCaptor.getValue()).contains(4);
        assertThat(paramsCaptor.getValue()).doesNotContain(Date.valueOf(LocalDate.of(2026, 7, 19)));
    }

    @ParameterizedTest
    @CsvSource({ "1, 250", "5, 250", "2, -250", "3, -250", "4, -250" })
    void mapsARowAndShowsTheNaturalSideOfTheAccountAsPositive(final int classification, final String balance) throws Exception {
        final ResultSet rs = mock(ResultSet.class);
        when(rs.findColumn("classification")).thenReturn(7);
        when(rs.getInt(7)).thenReturn(classification);
        when(rs.getBigDecimal("signedNet")).thenReturn(new BigDecimal("250"));
        when(rs.findColumn("glAccountId")).thenReturn(8);
        when(rs.getLong(8)).thenReturn(15L);
        when(rs.getString("glCode")).thenReturn("1001");
        when(rs.getString("parentGlCode")).thenReturn("1000");
        when(this.jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> List.of(invocation.<RowMapper<?>>getArgument(1).mapRow(rs, 0)));

        final GlAccountEnquiryData row = this.service.enquire(GlAccountEnquiryRequest.builder().officeId(1L).build()).getFirst();

        assertThat(row.getBalance()).isEqualByComparingTo(balance);
        assertThat(row.getType()).isEqualTo(classification);
        assertThat(row.getGlAccountId()).isEqualTo(15L);
        assertThat(row.getGlCode()).isEqualTo("1001");
        assertThat(row.getParentGlCode()).isEqualTo("1000");
    }

    @Test
    void usesTheMonthEndSnapshotWhenThereIsNoDailyOne() {
        final LocalDate monthEnd = LocalDate.of(2026, 3, 31);
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), eq("DAILY"), any(), any()))
                .thenThrow(new EmptyResultDataAccessException(1));
        when(this.jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), eq("MONTHLY"), any())).thenAnswer(invocation -> {
            final ResultSet rs = mock(ResultSet.class);
            when(rs.getDate(1)).thenReturn(Date.valueOf(monthEnd));
            return invocation.<RowMapper<?>>getArgument(1).mapRow(rs, 0);
        });

        this.service.enquire(GlAccountEnquiryRequest.builder().officeId(1L).build());

        final ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).query(ArgumentMatchers.contains("WHERE o.hierarchy LIKE ?"), any(RowMapper.class), params.capture());
        assertThat(params.getValue()).containsExactly(Date.valueOf(monthEnd), "MONTHLY", Date.valueOf(LocalDate.of(2026, 7, 19)),
                Date.valueOf(monthEnd), ".3.%", 1L);
    }
}
