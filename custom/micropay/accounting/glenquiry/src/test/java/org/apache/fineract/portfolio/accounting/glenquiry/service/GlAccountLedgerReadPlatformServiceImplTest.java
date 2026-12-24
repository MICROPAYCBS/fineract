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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.exception.OfficeNotFoundException;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountLedgerData;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountLedgerRequest;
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
import org.mockito.stubbing.Answer;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GlAccountLedgerReadPlatformServiceImplTest {

    private static final LocalDate SNAPSHOT_DATE = LocalDate.of(2026, 6, 29);

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private GlAccountLedgerDataValidator dataValidator;

    @InjectMocks
    private GlAccountLedgerReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        doNothing().when(this.dataValidator).validate(any());
    }

    @Test
    void emptyPeriodWithNonZeroOpeningReturnsClosingEqualsOpeningAndNullLastUpdated() throws Exception {
        stubAccountOfficeAndDepartment();
        stubNoSnapshotWatermark();
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("SUM(CASE WHEN je.type_enum"), eq(BigDecimal.class),
                any(Object[].class))).thenReturn(new BigDecimal("1000.00"));
        when(this.jdbcTemplate.query(ArgumentMatchers.contains("ORDER BY je.entry_date ASC"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());

        final GlAccountLedgerData result = this.service.retrieveLedger(request());

        assertThat(result.getEntries()).isEmpty();
        assertThat(result.getSummary().getOpeningBalance()).isEqualByComparingTo("1000.00");
        assertThat(result.getSummary().getClosingBalance()).isEqualByComparingTo("1000.00");
        assertThat(result.getSummary().getTotalDebit()).isEqualByComparingTo("0");
        assertThat(result.getSummary().getTotalCredit()).isEqualByComparingTo("0");
        assertThat(result.getSummary().getLastUpdated()).isNull();
    }

    @Test
    void emptyPeriodWithZeroOpeningStillReturnsSummary() throws Exception {
        stubAccountOfficeAndDepartment();
        stubNoSnapshotWatermark();
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("SUM(CASE WHEN je.type_enum"), eq(BigDecimal.class),
                any(Object[].class))).thenReturn(BigDecimal.ZERO);
        when(this.jdbcTemplate.query(ArgumentMatchers.contains("ORDER BY je.entry_date ASC"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());

        final GlAccountLedgerData result = this.service.retrieveLedger(request());

        assertThat(result.getEntries()).isEmpty();
        assertThat(result.getSummary().getOpeningBalance()).isEqualByComparingTo("0");
        assertThat(result.getSummary().getClosingBalance()).isEqualByComparingTo("0");
        assertThat(result.getSummary().getLastUpdated()).isNull();
    }

    @Test
    void periodWithActivityBuildsRunningBalancesNewestFirstAndLastUpdated() throws Exception {
        stubAccountOfficeAndDepartment();
        stubNoSnapshotWatermark();
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("SUM(CASE WHEN je.type_enum"), eq(BigDecimal.class),
                any(Object[].class))).thenReturn(new BigDecimal("1000.00"));

        final OffsetDateTime older = OffsetDateTime.of(2026, 7, 5, 10, 0, 0, 0, ZoneOffset.UTC);
        final OffsetDateTime newer = OffsetDateTime.of(2026, 7, 10, 14, 32, 1, 0, ZoneOffset.UTC);

        when(this.jdbcTemplate.query(ArgumentMatchers.contains("ORDER BY je.entry_date ASC"), any(RowMapper.class), any(Object[].class)))
                .thenAnswer((Answer<List<?>>) invocation -> {
                    @SuppressWarnings("unchecked")
                    final RowMapper<Object> mapper = invocation.getArgument(1);
                    return List.of(//
                            mapper.mapRow(periodLineRs(1L, LocalDate.of(2026, 7, 5), "T1", "Older", true, "100.00", "0", "100.00", older),
                                    0),
                            mapper.mapRow(periodLineRs(2L, LocalDate.of(2026, 7, 10), "T2", "Newer", false, "0", "25.00", "-25.00", newer),
                                    1));
                });

        final GlAccountLedgerData result = this.service.retrieveLedger(request());

        assertThat(result.getSummary().getOpeningBalance()).isEqualByComparingTo("1000.00");
        assertThat(result.getEntries()).hasSize(2);
        assertThat(result.getEntries().get(0).getTransactionId()).isEqualTo("T2");
        assertThat(result.getEntries().get(0).getSource()).isEqualTo("System");
        assertThat(result.getEntries().get(0).getRunningBalance()).isEqualByComparingTo("1075.00");
        assertThat(result.getEntries().get(1).getTransactionId()).isEqualTo("T1");
        assertThat(result.getEntries().get(1).getSource()).isEqualTo("Manual");
        assertThat(result.getEntries().get(1).getRunningBalance()).isEqualByComparingTo("1100.00");
        assertThat(result.getSummary().getClosingBalance()).isEqualByComparingTo("1075.00");
        assertThat(result.getSummary().getTotalDebit()).isEqualByComparingTo("100.00");
        assertThat(result.getSummary().getTotalCredit()).isEqualByComparingTo("25.00");
        assertThat(result.getSummary().getLastUpdated()).isEqualTo(newer);
    }

    /** The raw net is debits less credits: 400 in the snapshot and 600 after it. */
    @ParameterizedTest
    @CsvSource({ "1, 1000, 2", "5, 1000, 2", "2, -1000, 1", "3, -1000, 1", "4, -1000, 1" })
    void openingAddsTheSnapshotAndLaterEntriesAndShowsTheNaturalSideOfTheAccountAsPositive(final int classification, final String opening,
            final int positiveEntryType) throws Exception {
        stubAccountOfficeAndDepartment(classification);
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("MAX(s.snapshot_date)"), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> {
                    final ResultSet rs = mock(ResultSet.class);
                    when(rs.getDate(1)).thenReturn(Date.valueOf(SNAPSHOT_DATE));
                    return invocation.<RowMapper<?>>getArgument(1).mapRow(rs, 0);
                });
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("SUM(s.closing_balance_foreign)"), eq(BigDecimal.class),
                any(Object[].class))).thenReturn(new BigDecimal("400"));
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("je.entry_date > ?"), eq(BigDecimal.class), any(Object[].class)))
                .thenReturn(new BigDecimal("600"));

        final GlAccountLedgerData result = this.service.retrieveLedger(request());

        assertThat(result.getSummary().getOpeningBalance()).isEqualByComparingTo(opening);
        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).query(sql.capture(), any(RowMapper.class), params.capture());
        assertThat(sql.getValue()).contains("je.type_enum = 2 THEN je.amount ELSE 0 END AS debit",
                "je.type_enum = 1 THEN je.amount ELSE 0 END AS credit", "je.type_enum = ? THEN je.amount ELSE -je.amount END AS movement");
        assertThat(params.getValue()[0]).isEqualTo(positiveEntryType);
    }

    @Test
    void usesTheMonthEndSnapshotWhenThereIsNoDailyOne() throws Exception {
        stubAccountOfficeAndDepartment();
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("MAX(s.snapshot_date)"), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> "MONTHLY".equals(invocation.getArgument(3)) ? SNAPSHOT_DATE : null);

        this.service.retrieveLedger(request());

        final ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForObject(ArgumentMatchers.contains("SUM(s.closing_balance_foreign)"), eq(BigDecimal.class),
                params.capture());
        assertThat(params.getValue()).startsWith(1L, Date.valueOf(SNAPSHOT_DATE), "MONTHLY", 15L, "UGX");
    }

    @Test
    void unknownAccountAndOfficeAreReportedAsNotFound() throws Exception {
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("FROM acc_gl_account"), any(RowMapper.class), any()))
                .thenThrow(new EmptyResultDataAccessException(1));
        assertThatThrownBy(() -> this.service.retrieveLedger(request())).isInstanceOf(GLAccountNotFoundException.class);

        reset(this.jdbcTemplate);
        stubAccountOfficeAndDepartment();
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("FROM m_office WHERE id"), any(RowMapper.class), any()))
                .thenThrow(new EmptyResultDataAccessException(1));
        assertThatThrownBy(() -> this.service.retrieveLedger(request())).isInstanceOf(OfficeNotFoundException.class);
    }

    @Test
    void anOfficeOutsideTheUsersOwnIsRefusedBeforeAnyBalanceIsRead() throws Exception {
        stubAccountOfficeAndDepartment();
        doThrow(new NoAuthorizationException("no")).when(this.context).validateAccessRights(".");

        assertThatThrownBy(() -> this.service.retrieveLedger(request())).isInstanceOf(NoAuthorizationException.class);

        verify(this.jdbcTemplate, never()).queryForObject(anyString(), eq(BigDecimal.class), any(Object[].class));
        verify(this.jdbcTemplate, never()).query(anyString(), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void anUnknownDepartmentHasNoName() throws Exception {
        stubAccountOfficeAndDepartment();
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("FROM m_department"), eq(String.class), any()))
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThat(this.service.retrieveLedger(request()).getDepartmentName()).isNull();
    }

    private void stubAccountOfficeAndDepartment() throws Exception {
        stubAccountOfficeAndDepartment(1);
    }

    private void stubAccountOfficeAndDepartment(final int classification) throws Exception {
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("FROM acc_gl_account"), any(RowMapper.class), any()))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    final RowMapper<Object> mapper = invocation.getArgument(1);
                    final ResultSet rs = mock(ResultSet.class);
                    when(rs.getLong("id")).thenReturn(15L);
                    when(rs.getString("gl_code")).thenReturn("100001");
                    when(rs.getString("name")).thenReturn("Cash on Hand");
                    when(rs.findColumn("classification_enum")).thenReturn(7);
                    when(rs.getInt(7)).thenReturn(classification);
                    when(rs.wasNull()).thenReturn(false);
                    return mapper.mapRow(rs, 0);
                });
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("FROM m_office WHERE id"), any(RowMapper.class), any()))
                .thenAnswer(invocation -> {
                    final ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("name")).thenReturn("Head Office");
                    when(rs.getString("hierarchy")).thenReturn(".");
                    return invocation.<RowMapper<?>>getArgument(1).mapRow(rs, 0);
                });
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("FROM m_department"), eq(String.class), any()))
                .thenReturn("Information Technology");
    }

    private void stubNoSnapshotWatermark() {
        when(this.jdbcTemplate.queryForObject(ArgumentMatchers.contains("MAX(s.snapshot_date)"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(null);
    }

    private static ResultSet periodLineRs(final long id, final LocalDate entryDate, final String transactionId, final String description,
            final boolean manualEntry, final String debit, final String credit, final String movement, final OffsetDateTime createdOnUtc)
            throws Exception {
        final ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(id);
        when(rs.getDate("entryDate")).thenReturn(Date.valueOf(entryDate));
        when(rs.getString("transactionId")).thenReturn(transactionId);
        when(rs.getString("description")).thenReturn(description);
        when(rs.getBoolean("manualEntry")).thenReturn(manualEntry);
        when(rs.getBigDecimal("debit")).thenReturn(new BigDecimal(debit));
        when(rs.getBigDecimal("credit")).thenReturn(new BigDecimal(credit));
        when(rs.getBigDecimal("movement")).thenReturn(new BigDecimal(movement));
        when(rs.getTimestamp("createdOnUtc")).thenReturn(Timestamp.from(createdOnUtc.toInstant()));
        when(rs.wasNull()).thenReturn(false);
        return rs;
    }

    private static GlAccountLedgerRequest request() {
        return GlAccountLedgerRequest.builder() //
                .glAccountId(15L) //
                .startDate(LocalDate.of(2026, 7, 1)) //
                .endDate(LocalDate.of(2026, 7, 16)) //
                .officeId(1L) //
                .currencyCode("UGX") //
                .departmentId(2L) //
                .build();
    }
}
