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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.fineract.treasury.deal.DealClassification;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.InstrumentKind;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryAccountType;
import org.apache.fineract.treasury.domain.TreasuryAssetClassRule;
import org.apache.fineract.treasury.domain.TreasuryDeal;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.domain.TreasuryDealType;
import org.apache.fineract.treasury.domain.TreasuryRatioComponent;
import org.apache.fineract.treasury.domain.TreasuryRunLine;
import org.apache.fineract.treasury.domain.TreasuryRunLineRepository;
import org.apache.fineract.treasury.liquidity.Bucket;
import org.apache.fineract.treasury.liquidity.ComponentType;
import org.apache.fineract.treasury.liquidity.LadderMetric;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** What a ratio reads: the GL by account, prefix or range, the holdings of an asset class and the ladder's flows. */
class TreasuryRatioInputsTest {

    private static final LocalDate AS_OF = LocalDate.of(2026, 10, 16);

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryBalanceReader balances = mock(TreasuryBalanceReader.class);
    private final TreasuryDealRepository deals = mock(TreasuryDealRepository.class);
    private final TreasuryDealTypeService dealTypes = mock(TreasuryDealTypeService.class);
    private final TreasuryPledgeService pledges = mock(TreasuryPledgeService.class);
    private final TreasuryRunLineRepository runLines = mock(TreasuryRunLineRepository.class);
    private final TreasuryRatioInputs inputs = new TreasuryRatioInputs(this.jdbc, this.accounts, this.balances, this.deals, this.dealTypes,
            this.pledges, this.runLines);
    private final List<TreasuryDeal> settled = new ArrayList<>();

    @BeforeEach
    void setUp() {
        for (final InstrumentKind kind : InstrumentKind.values()) {
            final TreasuryDealType type = new TreasuryDealType();
            type.setInstrumentKind(kind);
            when(this.dealTypes.find((long) kind.ordinal())).thenReturn(type);
        }
        when(this.deals.findByStatusAndCurrencyCodeOrderByIdAsc(DealStatus.SETTLED, "UGX")).thenReturn(this.settled);
    }

    @Test
    void theGlByAccountPrefixOrRange() {
        final TreasuryRatioComponent account = component(ComponentType.GL_ACCOUNT);
        account.setGlAccountId(88L);
        final TreasuryRatioComponent prefix = component(ComponentType.GL_ACCOUNT);
        prefix.setGlCodePrefix("21");
        final TreasuryRatioComponent range = component(ComponentType.GL_ACCOUNT);
        range.setGlCodeFrom("2100");
        range.setGlCodeTo("2199");
        assertThat(this.inputs.gl(account, AS_OF, "UGX", null)).as("no entries").isZero();
        when(this.jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(BigDecimal.class))).thenReturn(BigDecimal.TEN);
        assertThat(this.inputs.gl(prefix, AS_OF, "UGX", 3L)).isEqualByComparingTo("10");
        this.inputs.gl(range, AS_OF, "UGX", null);

        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<MapSqlParameterSource> params = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(this.jdbc, org.mockito.Mockito.times(3)).queryForObject(sql.capture(), params.capture(), eq(BigDecimal.class));
        assertThat(sql.getAllValues().get(0)).endsWith("g.id = :glAccountId");
        assertThat(params.getAllValues().get(1).getValues()).containsEntry("prefix", "21%").containsEntry("officeId", 3L);
        assertThat(params.getAllValues().get(2).getValues()).containsEntry("from", "2100").containsEntry("to", "2199");

        assertThat(TreasuryRatioInputs.reference(account)).isEqualTo("GL account 88");
        assertThat(TreasuryRatioInputs.reference(prefix)).isEqualTo("GL codes 21*");
        assertThat(TreasuryRatioInputs.reference(range)).isEqualTo("GL codes 2100 to 2199");
        final TreasuryRatioComponent assets = component(ComponentType.ASSET_CLASS);
        assets.setAssetClass("CASH");
        assertThat(TreasuryRatioInputs.reference(assets)).isEqualTo("Asset class CASH");
        final TreasuryRatioComponent metric = component(ComponentType.LADDER_METRIC);
        metric.setLadderMetric(LadderMetric.INFLOWS);
        metric.setMetricDays(30);
        assertThat(TreasuryRatioInputs.reference(metric)).isEqualTo("INFLOWS over 30 days");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theAccountsOfTheClassInTheCurrencyAndOffice() {
        final TreasuryAccount bank = account(1L, TreasuryAccountType.BANK, "UGX", 1L);
        final TreasuryAccount branch = account(2L, TreasuryAccountType.BANK, "UGX", 3L);
        final TreasuryAccount dollars = account(3L, TreasuryAccountType.BANK, "USD", 1L);
        final TreasuryAccount trust = account(4L, TreasuryAccountType.TRUST, "UGX", 1L);
        when(this.accounts.findByStatusOrderByIdAsc(TreasuryAccountStatus.ACTIVE)).thenReturn(List.of(bank, branch, dollars, trust));
        when(this.balances.glBalances(any(), eq(AS_OF))).thenAnswer(call -> ((List<Long>) call.getArgument(0)).stream()
                .collect(java.util.stream.Collectors.toMap(id -> id, id -> BigDecimal.valueOf(id * 100))));
        final TreasuryAssetClassRule rule = new TreasuryAssetClassRule();
        rule.setAccountTypes("BANK, VAULT");
        assertThat(this.inputs.asset(rule, AS_OF, "UGX", null, 0).source()).isEqualByComparingTo("300");
        assertThat(this.inputs.asset(rule, AS_OF, "UGX", 3L, 0).source()).isEqualByComparingTo("200");
    }

    @Test
    void holdingsAtTheirCarryingAmountLessWhatIsPledgedOrMaturesTooLate() {
        final TreasuryDeal bond = deal(41L, InstrumentKind.GOVERNMENT_BOND, "1000", 90);
        bond.setInterestAccrued(new BigDecimal("50"));
        bond.setFairValueAdjustment(new BigDecimal("30"));
        bond.setClassification(DealClassification.FVOCI);
        bond.setEclAllowance(new BigDecimal("20"));
        final TreasuryDeal late = deal(42L, InstrumentKind.GOVERNMENT_BOND, "500", 400);
        late.setEclAllowance(new BigDecimal("20"));
        when(this.pledges.encumberedAmounts(any(), eq(AS_OF))).thenReturn(Map.of(41L, new BigDecimal("250"), 42L, new BigDecimal("500")));
        final TreasuryAssetClassRule rule = kinds("GOVERNMENT_BOND");
        rule.setMaxMaturityDays(365);
        final TreasuryRatioInputs.AssetValue value = this.inputs.asset(rule, AS_OF, "UGX", null, 0);
        // 1,080 at fair value with no allowance taken off, and 480 at amortised cost less its allowance
        assertThat(value.source()).isEqualByComparingTo("1560");
        assertThat(value.excludedMaturity()).isEqualByComparingTo("480");
        assertThat(value.excludedPledged()).as("a quarter of the first").isEqualByComparingTo("270");
    }

    @Test
    void whichDealsTheClassHolds() {
        deal(41L, InstrumentKind.TREASURY_BILL, "1", 30);
        deal(42L, InstrumentKind.TREASURY_BILL, "10", 30).setOfficeId(3L);
        deal(43L, InstrumentKind.TREASURY_BILL, "100", 0);
        deal(44L, InstrumentKind.TREASURY_BILL, "1000", 30).setValueDate(AS_OF.plusDays(1));
        deal(45L, InstrumentKind.TREASURY_BILL, "10000", 30).setClassification(DealClassification.FVTPL);
        deal(46L, InstrumentKind.BORROWING, "100000", 30);
        deal(47L, InstrumentKind.MONEY_MARKET_PLACEMENT, "1000000", 30);
        assertThat(this.inputs.asset(kinds("TREASURY_BILL,BORROWING"), AS_OF, "UGX", null, 0).source()).isEqualByComparingTo("10011");
        assertThat(this.inputs.asset(kinds("TREASURY_BILL"), AS_OF, "UGX", 3L, 0).source()).isEqualByComparingTo("10");
        final TreasuryAssetClassRule amortised = kinds("TREASURY_BILL");
        amortised.setClassifications("AMORTISED_COST");
        assertThat(this.inputs.asset(amortised, AS_OF, "UGX", null, 0).source()).isEqualByComparingTo("11");
        final TreasuryAssetClassRule byType = new TreasuryAssetClassRule();
        byType.setDealTypeIds(String.valueOf(InstrumentKind.MONEY_MARKET_PLACEMENT.ordinal()));
        assertThat(this.inputs.asset(byType, AS_OF, "UGX", null, 0).source()).isEqualByComparingTo("1000000");
        assertThat(this.inputs.asset(new TreasuryAssetClassRule(), AS_OF, "UGX", null, 0).source()).isZero();
    }

    @Test
    void theLaddersFlowsWithinTheDays() {
        final List<Bucket> buckets = List.of(new Bucket(1, "ON", "Overnight", 0, 1), new Bucket(2, "D30", "To a month", 2, 30),
                new Bucket(3, "LATER", "Later", 31, null));
        when(this.runLines.findByRunIdOrderByBucketSeqAscIdAsc(10L)).thenReturn(List.of(line("ON", LadderSourceCode.OPENING, "9999", "0"),
                line("ON", LadderSourceCode.LOANS, "100", "0"), line("D30", LadderSourceCode.SAVINGS, "0", "120"),
                line("D30", LadderSourceCode.TOTAL, "7777", "7777"), line("LATER", LadderSourceCode.LOANS, "5555", "0")));
        assertThat(metric(LadderMetric.INFLOWS, null, buckets)).isEqualByComparingTo("100");
        assertThat(metric(LadderMetric.OUTFLOWS, 30, buckets)).isEqualByComparingTo("120");
        assertThat(metric(LadderMetric.OUTFLOWS, 1, buckets)).isZero();
        assertThat(metric(LadderMetric.NET_OUTFLOWS, 30, buckets)).as("inflows count up to 75% of the outflows").isEqualByComparingTo("30");
    }

    private BigDecimal metric(final LadderMetric metric, final Integer days, final List<Bucket> buckets) {
        final TreasuryRatioComponent component = component(ComponentType.LADDER_METRIC);
        component.setLadderMetric(metric);
        component.setMetricDays(days);
        return this.inputs.metric(component, 10L, buckets);
    }

    private static TreasuryRatioComponent component(final ComponentType type) {
        final TreasuryRatioComponent component = new TreasuryRatioComponent();
        component.setComponentType(type);
        return component;
    }

    private static TreasuryAssetClassRule kinds(final String kinds) {
        final TreasuryAssetClassRule rule = new TreasuryAssetClassRule();
        rule.setInstrumentKinds(kinds);
        return rule;
    }

    private static TreasuryAccount account(final long id, final TreasuryAccountType type, final String currency, final long office) {
        final TreasuryAccount account = new TreasuryAccount();
        account.setId(id);
        account.setAccountType(type);
        account.setCurrencyCode(currency);
        account.setOfficeId(office);
        return account;
    }

    private TreasuryDeal deal(final long id, final InstrumentKind kind, final String amount, final int daysLeft) {
        final TreasuryDeal deal = new TreasuryDeal();
        deal.setId(id);
        deal.setDealTypeId((long) kind.ordinal());
        deal.setOfficeId(1L);
        deal.setCurrencyCode("UGX");
        deal.setAmount(new BigDecimal(amount));
        deal.setConsideration(new BigDecimal(amount));
        deal.setAccruedInterestPurchased(BigDecimal.ZERO);
        deal.setPremium(BigDecimal.ZERO);
        deal.setDiscount(BigDecimal.ZERO);
        deal.setClassification(DealClassification.AMORTISED_COST);
        deal.setStatus(DealStatus.SETTLED);
        deal.setValueDate(AS_OF.minusDays(30));
        deal.setMaturityDate(AS_OF.plusDays(daysLeft));
        this.settled.add(deal);
        return deal;
    }

    private static TreasuryRunLine line(final String bucket, final LadderSourceCode source, final String inflow, final String outflow) {
        final TreasuryRunLine line = new TreasuryRunLine();
        line.setBucketCode(bucket);
        line.setSource(source);
        line.setInflow(new BigDecimal(inflow));
        line.setOutflow(new BigDecimal(outflow));
        return line;
    }
}
