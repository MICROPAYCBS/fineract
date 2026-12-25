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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryPositionData;
import org.apache.fineract.treasury.data.TreasuryPositionSummaryData;
import org.apache.fineract.treasury.exception.TreasuryAccountNotFoundException;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.service.TreasuryPositionCalculator.LastSnapshot;
import org.apache.fineract.treasury.service.TreasuryPositionCalculator.ReconStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

/** Treasury accounts and their positions, from the rows of a mocked database. */
class TreasuryAccountReadTest {

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryBalanceReader balances = mock(TreasuryBalanceReader.class);
    private final TreasuryReconciliationReadService reconciliation = mock(TreasuryReconciliationReadService.class);
    private final TreasuryAccountReadPlatformServiceImpl service = new TreasuryAccountReadPlatformServiceImpl(this.jdbc, this.balances,
            this.reconciliation);

    private final List<Map<String, Object>> rows = new ArrayList<>();
    private String sql;
    private MapSqlParameterSource params;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StoredEntities.setTenant();
        when(this.jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenAnswer(call -> {
            this.sql = call.getArgument(0);
            this.params = call.getArgument(1);
            return StoredEntities.rows(this.rows, call.getArgument(2));
        });
        when(this.reconciliation.reconStatus(anyLong())).thenReturn(new ReconStatus(LimitFixtures.AS_OF.minusDays(2), 4L));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void accountsAreFilteredByWhatIsGiven() {
        this.service.retrieveAccounts(null, " ", null, "");
        assertThat(this.sql).doesNotContain("WHERE").endsWith("ORDER BY t.office_id, t.currency_code, t.code");

        this.service.retrieveAccounts(2L, " ugx ", "bank", "active");
        assertThat(this.sql).contains(
                "WHERE t.office_id = :officeId AND t.currency_code = :currencyCode AND t.account_type = :accountType AND t.status = :status");
        assertThat(this.params.getValues()).containsEntry("officeId", 2L).containsEntry("currencyCode", "UGX")
                .containsEntry("accountType", "BANK").containsEntry("status", "ACTIVE");
    }

    @Test
    void anUnknownAccountIsNotFound() {
        assertThatThrownBy(() -> this.service.retrieveAccount(9L)).isInstanceOf(TreasuryAccountNotFoundException.class);
        assertThatThrownBy(() -> this.service.retrievePosition(9L)).isInstanceOf(TreasuryAccountNotFoundException.class);
    }

    @Test
    void aPositionIsTheBalanceWithTheLastSnapshotAndReconciliation() {
        account(1L);
        when(this.balances.glBalances(List.of(1L), null)).thenReturn(Map.of(1L, new BigDecimal("50")));
        when(this.balances.lastSnapshots(List.of(1L)))
                .thenReturn(Map.of(1L, new LastSnapshot(LimitFixtures.AS_OF.minusDays(1), new BigDecimal("40"), "WITHIN")));

        final TreasuryPositionData position = this.service.retrievePosition(1L);

        assertThat(position.balance()).isEqualByComparingTo("50");
        assertThat(position.pendingIn()).isZero();
        assertThat(position.projectedBalance()).isEqualByComparingTo("50");
        assertThat(position.lastSnapshotBalance()).isEqualByComparingTo("40");
        assertThat(position.lastReconciledDate()).isEqualTo(LimitFixtures.AS_OF.minusDays(2));
        assertThat(position.unreconciledCount()).isEqualTo(4L);
    }

    @Test
    void positionsAreOfActiveAccountsTotalledPerOfficeAndCurrency() {
        account(1L);
        account(2L);
        when(this.balances.glBalances(List.of(1L, 2L), null)).thenReturn(Map.of(1L, new BigDecimal("50"), 2L, new BigDecimal("7")));

        final List<TreasuryPositionSummaryData> positions = this.service.retrievePositions(1L, "UGX");

        assertThat(positions).hasSize(1);
        assertThat(positions.getFirst().accountCount()).isEqualTo(2);
        assertThat(positions.getFirst().balance()).isEqualByComparingTo("57");
        assertThat(this.params.getValues()).containsEntry("status", "ACTIVE");
    }

    private void account(final long id) {
        this.rows.add(Map.of("id", id, "code", "A" + id, "name", "Account", "account_type", "BANK", "gl_account_id", 30L, "office_id", 1L,
                "office_name", "Head Office", "currency_code", "UGX", "status", "ACTIVE"));
    }
}
