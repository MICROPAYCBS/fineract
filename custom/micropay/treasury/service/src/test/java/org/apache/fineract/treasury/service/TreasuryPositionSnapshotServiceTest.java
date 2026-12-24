/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryLevelStatus;
import org.apache.fineract.treasury.domain.TreasuryPositionSnapshot;
import org.apache.fineract.treasury.domain.TreasuryPositionSnapshotRepository;
import org.apache.fineract.treasury.service.TreasuryPositionSnapshotService.SnapshotSummary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

/** The day-end snapshot over the balances read from the GL. */
class TreasuryPositionSnapshotServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 16);

    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryPositionSnapshotRepository snapshots = mock(TreasuryPositionSnapshotRepository.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryBalanceReader reader = new TreasuryBalanceReader(this.jdbc);
    private final TreasuryPositionSnapshotService service = new TreasuryPositionSnapshotService(this.accounts, this.snapshots, this.reader);
    private final List<TreasuryPositionSnapshot> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        when(this.snapshots.save(any())).thenAnswer(call -> {
            this.saved.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(this.snapshots.findByTreasuryAccountIdAndBusinessDate(any(), any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theClosedDayIsWrittenWithLevelsAndPendingTransfers() {
        when(this.accounts.findByStatusOrderByIdAsc(TreasuryAccountStatus.ACTIVE)).thenReturn(List.of(account(1L), account(2L), account(3L)));
        rows("je.entry_date <= :asOf", "treasury_account_id", "gl_balance", Map.of(1L, "50", 2L, "300", 3L, "900"));
        rows("tr.from_account_id AS", "account_id", "amount", Map.of(2L, "20"));
        rows("tr.to_account_id AS", "account_id", "amount", Map.of(2L, "35", 3L, "5"));
        final TreasuryPositionSnapshot existing = new TreasuryPositionSnapshot();
        when(this.snapshots.findByTreasuryAccountIdAndBusinessDate(2L, TODAY.minusDays(1))).thenReturn(Optional.of(existing));

        final SnapshotSummary summary = this.service.snapshotClosedDay();

        assertThat(summary).isEqualTo(new SnapshotSummary(TODAY.minusDays(1), 3, 1, 1));
        assertThat(this.saved).extracting(TreasuryPositionSnapshot::getLevelStatus).containsExactly(TreasuryLevelStatus.BELOW_MIN,
                existing.getLevelStatus(), TreasuryLevelStatus.ABOVE_MAX);
        assertThat(this.saved.get(1)).as("a rerun overwrites the row").isSameAs(existing);
        assertThat(existing.getPendingOut()).isEqualByComparingTo("20");
        assertThat(existing.getPendingIn()).isEqualByComparingTo("35");
        assertThat(this.saved.getFirst().getPendingIn()).isEqualByComparingTo("0");
    }

    @Test
    void withoutAccountsNothingIsRead() {
        assertThat(this.reader.glBalances(List.of(), null)).isEmpty();
        assertThat(this.reader.lastSnapshots(List.of())).isEmpty();
        assertThat(this.reader.pending(List.of(), TODAY)).isEmpty();
        verifyNoInteractions(this.jdbc);
    }

    @Test
    void theLastSnapshotIsReadPerAccount() {
        doAnswer(call -> {
            final ResultSet rs = mock(ResultSet.class);
            when(rs.getLong("treasury_account_id")).thenReturn(1L);
            when(rs.getDate("business_date")).thenReturn(Date.valueOf(TODAY));
            when(rs.getObject("business_date", LocalDate.class)).thenReturn(TODAY);
            when(rs.getBigDecimal("gl_balance")).thenReturn(new BigDecimal("12"));
            when(rs.getString("level_status")).thenReturn("BELOW_MIN");
            call.<RowCallbackHandler>getArgument(2).processRow(rs);
            return null;
        }).when(this.jdbc).query(contains("m_treasury_position_snapshot"), any(SqlParameterSource.class), any(RowCallbackHandler.class));

        assertThat(this.reader.lastSnapshots(List.of(1L)).get(1L).toString()).contains("12", "BELOW_MIN", "2026-10-16");
    }

    private void rows(final String sqlPart, final String idColumn, final String amountColumn, final Map<Long, String> values) {
        doAnswer(call -> {
            for (final Map.Entry<Long, String> value : values.entrySet()) {
                final ResultSet rs = mock(ResultSet.class);
                when(rs.getLong(idColumn)).thenReturn(value.getKey());
                when(rs.getBigDecimal(amountColumn)).thenReturn(new BigDecimal(value.getValue()));
                call.<RowCallbackHandler>getArgument(2).processRow(rs);
            }
            return null;
        }).when(this.jdbc).query(contains(sqlPart), any(SqlParameterSource.class), any(RowCallbackHandler.class));
    }

    private static TreasuryAccount account(final Long id) {
        final TreasuryAccount account = new TreasuryAccount();
        account.setId(id);
        account.setCode("ACC-" + id);
        account.setCurrencyCode("UGX");
        account.setMinBalance(new BigDecimal("100"));
        account.setMaxBalance(new BigDecimal("500"));
        return account;
    }
}
