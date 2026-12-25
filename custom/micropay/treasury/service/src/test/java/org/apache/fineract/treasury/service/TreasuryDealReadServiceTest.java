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

import static org.apache.fineract.treasury.service.StoredEntities.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryDealData;
import org.apache.fineract.treasury.data.TreasuryMaturityData;
import org.apache.fineract.treasury.deal.CashflowStatus;
import org.apache.fineract.treasury.deal.DealCalculator.FlowType;
import org.apache.fineract.treasury.domain.TreasuryDealAccrual;
import org.apache.fineract.treasury.domain.TreasuryDealAccrualRepository;
import org.apache.fineract.treasury.domain.TreasuryDealCashflow;
import org.apache.fineract.treasury.domain.TreasuryDealCashflowRepository;
import org.apache.fineract.treasury.domain.TreasuryDealEclRepository;
import org.apache.fineract.treasury.domain.TreasuryDealEvent;
import org.apache.fineract.treasury.domain.TreasuryDealEventRepository;
import org.apache.fineract.treasury.domain.TreasuryDealEventType;
import org.apache.fineract.treasury.domain.TreasuryDealValuationRepository;
import org.apache.fineract.treasury.domain.TreasuryPledgeRepository;
import org.apache.fineract.treasury.domain.TreasurySetting;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.service.TreasuryDealReadService.DealFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

/** Deals as they are shown, from the rows of a mocked database. */
class TreasuryDealReadServiceTest {

    private static final LocalDate TODAY = LimitFixtures.AS_OF;

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryDealCashflowRepository cashflows = mock(TreasuryDealCashflowRepository.class);
    private final TreasuryDealEventRepository events = mock(TreasuryDealEventRepository.class);
    private final TreasuryDealAccrualRepository accruals = mock(TreasuryDealAccrualRepository.class);
    private final TreasurySettingService settings = mock(TreasurySettingService.class);
    private final TreasuryDealReadService service = new TreasuryDealReadService(this.jdbc, this.cashflows, this.events, this.accruals,
            mock(TreasuryPledgeRepository.class), mock(TreasuryDealValuationRepository.class), mock(TreasuryDealEclRepository.class),
            this.settings);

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
        final TreasurySetting setting = new TreasurySetting();
        setting.setRolloverWindowDays(5);
        when(this.settings.settingsFor("UGX")).thenReturn(setting);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void withoutAFilterEveryDealIsListed() {
        deal("MONEY_MARKET_PLACEMENT", "SETTLED");
        deal("BORROWING", "SETTLED");

        assertThat(this.service.retrieveDeals(new DealFilter(" ", null, null, null, null))).hasSize(2)
                .allSatisfy(d -> assertThat(d.cashflows()).isEmpty());
        assertThat(this.sql).doesNotContain("d.status = :status", "d.deal_type_id = :", "d.maturity_date >=")
                .endsWith("ORDER BY d.maturity_date, d.id");
        assertThat(this.params.getValues()).containsOnlyKeys("asOf").containsEntry("asOf", TODAY);
        verify(this.settings, times(1)).settingsFor("UGX");
    }

    @Test
    void filtersAreCombined() {
        this.service.retrieveDeals(new DealFilter(" settled ", 3L, 4L, TODAY, TODAY.plusDays(9)));

        assertThat(this.sql).contains("WHERE d.status = :status AND d.deal_type_id = :dealTypeId AND d.counterparty_id = :counterpartyId"
                + " AND d.maturity_date >= :maturityFrom AND d.maturity_date <= :maturityTo");
        assertThat(this.params.getValues()).containsEntry("status", "SETTLED").containsEntry("dealTypeId", 3L)
                .containsEntry("counterpartyId", 4L).containsEntry("maturityFrom", TODAY).containsEntry("maturityTo", TODAY.plusDays(9));
    }

    @Test
    void oneDealIsShownWithItsHistory() {
        deal("MONEY_MARKET_PLACEMENT", "SETTLED").put("settled_by", 6L);
        final TreasuryDealCashflow flow = new TreasuryDealCashflow();
        flow.setSequenceNumber(1);
        flow.setFlowType(FlowType.values()[0]);
        flow.setStatus(CashflowStatus.EXPECTED);
        flow.setAmount(BigDecimal.TEN);
        when(this.cashflows.findByDealIdOrderBySequenceNumberAsc(1L)).thenReturn(List.of(flow));
        final TreasuryDealEvent event = new TreasuryDealEvent();
        event.setEventType(TreasuryDealEventType.SETTLED);
        event.setTransactionId("TR-DS-1");
        when(this.events.findByDealIdOrderByIdAsc(1L)).thenReturn(List.of(event));
        final TreasuryDealAccrual accrual = new TreasuryDealAccrual();
        accrual.setInterest(BigDecimal.ONE);
        when(this.accruals.findByDealIdOrderBySequenceNumberAsc(1L)).thenReturn(List.of(accrual));

        final TreasuryDealData deal = this.service.retrieveDeal(1L);

        assertThat(deal.settledBy()).isEqualTo(6L);
        assertThat(deal.closedBy()).isNull();
        assertThat(deal.counterpartyShortCode()).isEqualTo("STB");
        assertThat(deal.cashflows()).extracting(TreasuryDealData.Cashflow::status).containsExactly("EXPECTED");
        assertThat(deal.events()).extracting(TreasuryDealData.Event::transactionId).containsExactly("TR-DS-1");
        assertThat(deal.accruals()).extracting(TreasuryDealData.Accrual::interest).containsExactly(BigDecimal.ONE);
        assertThat(this.params.getValues()).containsEntry("id", 1L);
    }

    @Test
    void anUnknownDealIsNotFound() {
        assertRefused("deal.not.found", () -> this.service.retrieveDeal(9L));
    }

    @ParameterizedTest
    @CsvSource({ "MONEY_MARKET_PLACEMENT, SETTLED, , true", "BORROWING, SETTLED, , true", "MONEY_MARKET_PLACEMENT, CONFIRMED, , false",
            "MONEY_MARKET_PLACEMENT, SETTLED, 8, false", "TREASURY_BILL, SETTLED, , false", "GOVERNMENT_BOND, SETTLED, , false" })
    void aSettledDealThatEarnsSimpleInterestCanBeRolledOnceBeforeItMatures(final String kind, final String status, final Long rolledTo,
            final boolean open) {
        deal(kind, status).put("rolled_to_deal_id", rolledTo);

        final TreasuryDealData.Lifecycle lifecycle = this.service.retrieveDeal(1L).lifecycle();

        assertThat(lifecycle.rolloverWindowFrom()).isEqualTo(open ? TODAY.plusDays(25) : null);
        assertThat(lifecycle.rolloverWindowTo()).isEqualTo(open ? TODAY.plusDays(30) : null);
    }

    @ParameterizedTest
    @CsvSource({ "TREASURY_BILL, SETTLED, 0, 30, 100, 600", "TREASURY_BILL, SETTLED, 0, 30, 900, 0",
            "TREASURY_BILL, CONFIRMED, 0, 30, 0, 0", "TREASURY_BILL, SETTLED, 1, 30, 0, 0", "TREASURY_BILL, SETTLED, -30, 0, 0, 0",
            "TREASURY_BILL, SETTLED, -30, 1, 0, 700", "BORROWING, SETTLED, 0, 30, 0, 0" })
    void onlyAnAssetHeldTodayIsUnencumbered(final String kind, final String status, final int valueIn, final int maturityIn,
            final String pledged, final String free) {
        final Map<String, Object> row = deal(kind, status);
        row.put("value_date", TODAY.plusDays(valueIn));
        row.put("maturity_date", TODAY.plusDays(maturityIn));
        row.put("principal_settled", new BigDecimal("300"));
        row.put("pledged", new BigDecimal(pledged));

        final TreasuryDealData.Holding holding = this.service.retrieveDeal(1L).holding();

        assertThat(holding.unencumbered()).isEqualByComparingTo(free);
        assertThat(holding.pledged()).isEqualByComparingTo(pledged);
    }

    @ParameterizedTest
    @CsvSource({ "FVOCI, true, 12", "FVTPL, true, 0", "AMORTISED_COST, false, 0" })
    void theReserveInEquityIsForHoldingsAtFairValueThroughIt(final String classification, final boolean revalued, final String reserve) {
        final Map<String, Object> row = deal("GOVERNMENT_BOND", "SETTLED");
        row.put("classification", classification);
        row.put("fv_adjustment", new BigDecimal("10"));
        row.put("ecl_allowance", new BigDecimal("2"));
        row.put("ecl_stage", 3);

        final TreasuryDealData.Holding holding = this.service.retrieveDeal(1L).holding();

        assertThat(holding.revalued()).isEqualTo(revalued);
        assertThat(holding.ociReserve()).isEqualByComparingTo(reserve);
        assertThat(holding.stage3InterestOnGross()).isTrue();
    }

    @Test
    void theMaturityCalendarListsTheFlowsBetweenTheDates() {
        this.rows.add(Map.of("due_date", TODAY.plusDays(3), "deal_id", 1L, "cashflow_id", 7L, "amount", BigDecimal.TEN, "cashflow_status",
                "PARTIAL", "settled_amount", BigDecimal.ONE));

        final List<TreasuryMaturityData> calendar = this.service.retrieveMaturityCalendar(TODAY, TODAY.plusDays(7));

        assertThat(calendar).hasSize(1);
        assertThat(calendar.getFirst().dueDate()).isEqualTo(TODAY.plusDays(3));
        assertThat(calendar.getFirst().cashflowId()).isEqualTo(7L);
        assertThat(calendar.getFirst().settledAmount()).isEqualTo(BigDecimal.ONE);
        assertThat(this.params.getValues()).containsEntry("fromDate", TODAY).containsEntry("toDate", TODAY.plusDays(7));
        assertThat(this.sql).contains("NOT IN ('REJECTED', 'CANCELLED')");
    }

    private Map<String, Object> deal(final String kind, final String status) {
        final Map<String, Object> row = new HashMap<>(
                Map.of("id", this.rows.size() + 1L, "instrument_kind", kind, "status", status, "classification", "AMORTISED_COST",
                        "currency_code", "UGX", "counterparty_code", "STB", "value_date", TODAY, "maturity_date", TODAY.plusDays(30)));
        row.put("amount", new BigDecimal("1000"));
        for (final String zero : List.of("principal_settled", "pledged", "fv_adjustment", "ecl_allowance")) {
            row.put(zero, BigDecimal.ZERO);
        }
        this.rows.add(row);
        return row;
    }
}
