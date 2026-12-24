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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.fineract.treasury.data.TreasuryStressData;
import org.apache.fineract.treasury.deal.DealClassification;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.InstrumentKind;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAssetClassRule;
import org.apache.fineract.treasury.domain.TreasuryDeal;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.domain.TreasuryDealType;
import org.apache.fineract.treasury.domain.TreasuryFundingLine;
import org.apache.fineract.treasury.domain.TreasuryFundingLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunLine;
import org.apache.fineract.treasury.domain.TreasuryRunLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunStressBucket;
import org.apache.fineract.treasury.domain.TreasuryRunStressBucketRepository;
import org.apache.fineract.treasury.domain.TreasuryRunStressCapacity;
import org.apache.fineract.treasury.domain.TreasuryRunStressCapacityRepository;
import org.apache.fineract.treasury.domain.TreasuryRunStressLine;
import org.apache.fineract.treasury.domain.TreasuryRunStressLineRepository;
import org.apache.fineract.treasury.domain.TreasuryScenario;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.liquidity.Bucket;
import org.apache.fineract.treasury.liquidity.DealLadderSource;
import org.apache.fineract.treasury.liquidity.LadderFlow;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.treasury.stress.FundingLineStatus;
import org.apache.fineract.treasury.stress.FundingSourceType;
import org.apache.fineract.treasury.stress.ScenarioType;
import org.apache.fineract.treasury.stress.Shock;
import org.apache.fineract.treasury.stress.ShockSide;
import org.apache.fineract.treasury.stress.ShockType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A stress run: which holdings and funding lines count as capacity, what the scenario takes away, and what is stored.
 */
class TreasuryStressRunServiceTest {

    private static final LocalDate AS_OF = LimitFixtures.AS_OF;
    private static final long RULE_SET = 3L;
    private static final long SCENARIO = 4L;
    private static final long LADDER_RUN = 10L;

    private final TreasuryRuleSetService ruleSets = mock(TreasuryRuleSetService.class);
    private final TreasuryScenarioService scenarios = mock(TreasuryScenarioService.class);
    private final TreasuryDealTypeService dealTypeService = mock(TreasuryDealTypeService.class);
    private final DealLadderSource dealFlows = mock(DealLadderSource.class);
    private final TreasuryDealRepository deals = mock(TreasuryDealRepository.class);
    private final TreasuryFundingLineRepository fundingLines = mock(TreasuryFundingLineRepository.class);
    private final TreasuryRunLineRepository ladderLines = mock(TreasuryRunLineRepository.class);
    private final TreasuryRunStressLineRepository lines = mock(TreasuryRunStressLineRepository.class);
    private final TreasuryRunStressBucketRepository buckets = mock(TreasuryRunStressBucketRepository.class);
    private final TreasuryRunStressCapacityRepository capacity = mock(TreasuryRunStressCapacityRepository.class);
    private final TreasuryRatioInputs inputs = new TreasuryRatioInputs(null, mock(TreasuryAccountRepository.class),
            mock(TreasuryBalanceReader.class), this.deals, this.dealTypeService, mock(TreasuryPledgeService.class), this.ladderLines);
    private final TreasuryStressRunService service = new TreasuryStressRunService(this.ruleSets, this.scenarios, this.inputs,
            this.dealFlows, this.fundingLines, this.ladderLines, this.lines, this.buckets, this.capacity);
    private final List<TreasuryDeal> settled = new ArrayList<>();
    private final List<TreasuryRunLine> ladder = new ArrayList<>();
    private final List<TreasuryAssetClassRule> classes = new ArrayList<>();
    private final List<TreasuryFundingLine> funding = new ArrayList<>();
    private final List<Shock> shocks = new ArrayList<>();
    private final TreasuryRun run = LimitFixtures.run(11L, RunType.STRESS, null);

    @BeforeEach
    void setUp() {
        final List<TreasuryRunStressLine> savedLines = StoredEntities.keep(this.lines);
        final List<TreasuryRunStressBucket> savedBuckets = StoredEntities.keep(this.buckets);
        final List<TreasuryRunStressCapacity> savedCapacity = StoredEntities.keep(this.capacity);
        when(this.lines.findByRunIdOrderByBucketSeqAscIdAsc(11L)).thenReturn(savedLines);
        when(this.buckets.findByRunIdOrderByBucketSeqAscIdAsc(11L)).thenReturn(savedBuckets);
        when(this.capacity.findByRunIdOrderByIdAsc(11L)).thenReturn(savedCapacity);
        for (final InstrumentKind kind : InstrumentKind.values()) {
            final TreasuryDealType type = new TreasuryDealType();
            type.setId((long) kind.ordinal());
            type.setInstrumentKind(kind);
            when(this.dealTypeService.find(type.getId())).thenReturn(type);
        }
        // each holding pays its amount in at maturity
        when(this.dealFlows.inflows(any())).thenAnswer(call -> this.settled.stream()
                .filter(d -> call.<Collection<Long>>getArgument(0).contains(d.getId())).map(d -> LadderFlow
                        .contractual(LadderSourceCode.DEALS, "LINE", d.getDealTypeId(), "TYPE", d.getMaturityDate(), d.getAmount()))
                .toList());
        when(this.deals.findByStatusAndCurrencyCodeOrderByIdAsc(DealStatus.SETTLED, "UGX")).thenReturn(this.settled);
        when(this.ruleSets.buckets(RULE_SET)).thenReturn(List.of(new Bucket(1, "ON", "Overnight", 0, 1),
                new Bucket(2, "D8", "Two to eight days", 2, 8), new Bucket(3, "REST", "Beyond", 9, null)));
        when(this.ruleSets.assetClasses(RULE_SET)).thenReturn(this.classes);
        when(this.scenarios.shocks(SCENARIO)).thenReturn(this.shocks);
        when(this.ladderLines.findByRunIdOrderByBucketSeqAscIdAsc(LADDER_RUN)).thenReturn(this.ladder);
        when(this.fundingLines.findAllByOrderByCodeAsc()).thenReturn(this.funding);
    }

    @Test
    void aHoldingCountsOnlyInTheClassOfItsAccountingClassification() {
        // government bonds split as in BOU_FI_2023: held for trading in full, available for sale at a 10% haircut
        bond("1000", DealClassification.FVTPL);
        bond("500", DealClassification.FVOCI);
        bond("70", DealClassification.AMORTISED_COST);
        assetClass("GOVT_SEC_TRADING", "GOVERNMENT_BOND", "0").setClassifications("FVTPL");
        assetClass("GOVT_SEC_AFS", "GOVERNMENT_BOND", "10").setClassifications("FVOCI");
        final TreasuryStressData data = compute();
        assertThat(item(data, "GOVT_SEC_TRADING").eligibleAmount()).isEqualByComparingTo("1000");
        assertThat(item(data, "GOVT_SEC_AFS").sourceAmount()).isEqualByComparingTo("500");
        assertThat(item(data, "GOVT_SEC_AFS").eligibleAmount()).isEqualByComparingTo("450");
        assertThat(data.buckets().getFirst().liquidCapacity()).isEqualByComparingTo("1450");
    }

    @Test
    void aHoldingThatIsNotCountedStillPaysIn() {
        bond("1000", DealClassification.FVTPL);
        bond("70", DealClassification.AMORTISED_COST);
        assetClass("GOVT_SEC_TRADING", "GOVERNMENT_BOND", "0").setClassifications("FVTPL");
        ladder(3, "REST", LadderSourceCode.DEALS, (long) InstrumentKind.GOVERNMENT_BOND.ordinal(), "1070", "0");
        final TreasuryStressData data = compute();
        assertThat(data.lines().getFirst().stressedAmount()).as("held to maturity").isEqualByComparingTo("70");
        assertThat(data.buckets().getLast().position()).as("every shilling once").isEqualByComparingTo("1070");
    }

    @Test
    void theWorkedExampleOfTheReadme() {
        bond("150", DealClassification.AMORTISED_COST);
        assetClass("BONDS", "GOVERNMENT_BOND", "0");
        ladder(1, "ON", LadderSourceCode.OPENING, null, "100", "0");
        ladder(2, "D8", LadderSourceCode.SAVINGS, 7L, "-200", "0");
        ladder(3, "REST", LadderSourceCode.SAVINGS, 7L, "-50", "0");
        ladder(3, "REST", LadderSourceCode.TOTAL, null, "-9999", "0");
        shock(ShockType.MULTIPLY, "Outflows at 150%", "150", LadderSourceCode.SAVINGS, "D8");

        TreasuryStressData data = compute();
        assertThat(data.buckets()).extracting(TreasuryStressData.Bucket::code).containsExactly("ON", "D8", "REST");
        final TreasuryStressData.Bucket second = data.buckets().get(1);
        assertThat(second.baselineNet()).isEqualByComparingTo("-200");
        assertThat(second.stressedNet()).isEqualByComparingTo("-300");
        assertThat(second.stressedCumulative()).isEqualByComparingTo("-200");
        assertThat(second.position()).isEqualByComparingTo("-50");
        assertThat(data.survivalDays()).isEqualByComparingTo("7.83");
        assertThat(data.beyondHorizon()).isFalse();
        assertThat(data.baselineSurvivalDays()).as("-150 + 150 is not negative").isNull();
        assertThat(data.lines()).as("totals are left out").hasSize(3);
        assertThat(data.lines().get(1).shocks()).isEqualTo("Outflows at 150%");
        assertThat(data.lines().get(2).shocks()).isNull();

        this.funding.add(line(1L, "200", 5, FundingSourceType.COMMITTED_LINE_RECEIVED));
        data = computeAgain();
        assertThat(data.buckets()).extracting(TreasuryStressData.Bucket::fundingCapacity).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(BigDecimal.ZERO, new BigDecimal("200"), new BigDecimal("200"));
        assertThat(data.beyondHorizon()).isTrue();
        assertThat(data.survivalDays()).isNull();
    }

    @Test
    void holdingsCountedAsCapacityLeaveTheStressedLadderWithinTheCutOff() {
        deal(InstrumentKind.TREASURY_BILL, "100", DealClassification.AMORTISED_COST, 5);
        deal(InstrumentKind.TREASURY_BILL, "40", DealClassification.AMORTISED_COST, 60);
        assetClass("BILLS", "TREASURY_BILL", "0").setMaxMaturityDays(8);
        final TreasuryAssetClassRule illiquid = assetClass("PLACED", "MONEY_MARKET_PLACEMENT", "0");
        illiquid.setLiquid(false);
        final TreasuryAssetClassRule cash = assetClass("CASH", null, "0");
        cash.setAccountTypes("VAULT");
        final long bills = InstrumentKind.TREASURY_BILL.ordinal();
        ladder(2, "D8", LadderSourceCode.DEALS, bills, "100", "0");
        ladder(3, "REST", LadderSourceCode.DEALS, bills, "40", "0");
        ladder(2, "D8", LadderSourceCode.DEALS, (long) InstrumentKind.MONEY_MARKET_PLACEMENT.ordinal(), "30", "0");

        final TreasuryStressData data = compute();
        assertThat(data.capacity()).as("neither illiquid classes nor cash, which is the opening stock").hasSize(1);
        final TreasuryStressData.Capacity item = item(data, "BILLS");
        assertThat(item.sourceAmount()).isEqualByComparingTo("140");
        assertThat(item.excludedAmount()).isEqualByComparingTo("40");
        assertThat(item.eligibleAmount()).isEqualByComparingTo("100");
        assertThat(item.note()).isEqualTo("Beyond the cut-off 40, pledged 0");
        assertThat(data.lines()).extracting(TreasuryStressData.Line::stressedAmount).usingElementComparator(BigDecimal::compareTo)
                .as("the placement pays in, the bill within the cut-off is sold, the later bill pays in")
                .containsExactly(new BigDecimal("30"), BigDecimal.ZERO, new BigDecimal("40"));
    }

    @Test
    void aClassMayNameDealTypesRatherThanKinds() {
        bond("90", DealClassification.AMORTISED_COST);
        assetClass("NAMED", null, "0").setDealTypeIds(String.valueOf(InstrumentKind.GOVERNMENT_BOND.ordinal()));
        ladder(3, "REST", LadderSourceCode.DEALS, (long) InstrumentKind.GOVERNMENT_BOND.ordinal(), "90", "0");
        final TreasuryStressData data = compute();
        assertThat(item(data, "NAMED").eligibleAmount()).isEqualByComparingTo("90");
        assertThat(data.lines().getFirst().stressedAmount()).as("sold, so it does not also mature").isZero();
        assertThat(data.lines().getFirst().shocks()).isEqualTo("Monetised as counterbalancing capacity");
    }

    @Test
    void theScenariosHaircutsAddUpToAHundredAtMost() {
        bond("1000", DealClassification.AMORTISED_COST);
        assetClass("BONDS", "GOVERNMENT_BOND", "10");
        haircut("BONDS", "15");
        haircut("OTHER", "50");
        TreasuryStressData data = compute();
        assertThat(item(data, "BONDS").eligibleAmount()).as("1,000 x 90% x 85%").isEqualByComparingTo("765");
        assertThat(data.buckets().getFirst().baselineCapacity()).as("before the scenario").isEqualByComparingTo("900");

        haircut("BONDS", "95");
        data = computeAgain();
        assertThat(item(data, "BONDS").shockHaircut()).isEqualByComparingTo("100");
        assertThat(item(data, "BONDS").eligibleAmount()).isZero();
    }

    @Test
    void fundingLinesThatCountAndThoseTheScenarioFreezes() {
        this.funding.add(line(1L, "100", 0, FundingSourceType.COMMITTED_LINE_RECEIVED));
        this.funding.add(line(2L, "20", 0, FundingSourceType.REPO_BOU));
        this.funding.add(line(3L, "3", 0, FundingSourceType.SHAREHOLDER));
        final TreasuryFundingLine notRelied = line(4L, "9999", 0, FundingSourceType.UNCOMMITTED_LINE);
        notRelied.setIncludeInCapacity(false);
        this.funding.add(notRelied);
        final TreasuryFundingLine expired = line(5L, "9999", 0, FundingSourceType.COMMITTED_LINE_RECEIVED);
        expired.setExpiryDate(AS_OF.minusDays(1));
        this.funding.add(expired);
        this.shocks.add(
                new Shock(ShockType.FREEZE_LINE, "No repo", null, null, null, null, null, null, null, FundingSourceType.REPO_BOU, null));
        this.shocks.add(new Shock(ShockType.FREEZE_LINE, "No line 1", null, null, null, null, null, null, null, null, 1L));

        final TreasuryStressData data = compute();
        assertThat(data.capacity()).extracting(TreasuryStressData.Capacity::reference).containsExactly("F1", "F2", "F3");
        assertThat(data.capacity()).extracting(TreasuryStressData.Capacity::frozen).containsExactly(true, true, false);
        assertThat(item(data, "F2").note()).isEqualTo("REPO_BOU, frozen by the scenario");
        assertThat(data.buckets().getFirst().fundingCapacity()).isEqualByComparingTo("3");
        assertThat(data.buckets().getFirst().baselineCapacity()).isEqualByComparingTo("123");
    }

    @Test
    void aBranchHasNoFundingLinesAndOnlyItsOwnHoldings() {
        this.funding.add(line(1L, "100", 0, FundingSourceType.COMMITTED_LINE_RECEIVED));
        bond("1000", DealClassification.AMORTISED_COST);
        bond("50", DealClassification.AMORTISED_COST).setOfficeId(6L);
        assetClass("BONDS", "GOVERNMENT_BOND", "0");
        this.run.setOfficeId(6L);
        final TreasuryStressData data = compute();
        assertThat(data.capacity()).hasSize(1);
        assertThat(item(data, "BONDS").eligibleAmount()).isEqualByComparingTo("50");
    }

    @Test
    void theRunKeepsTheScenarioItUsed() {
        haircut("BONDS", "15");
        shock(ShockType.MULTIPLY, "Collections at 70%", "70", LadderSourceCode.LOANS, null);
        final TreasuryStressData data = compute();
        assertThat(data.scenarioCode()).isEqualTo("RUN");
        assertThat(data.scenarioVersion()).isEqualTo(2);
        final JsonObject snapshot = JsonParser.parseString(this.run.getConfigSnapshot()).getAsJsonObject();
        assertThat(snapshot.get("type").getAsString()).isEqualTo("COMBINED");
        assertThat(snapshot.getAsJsonArray("shocks")).hasSize(2);
        assertThat(snapshot.getAsJsonArray("shocks").get(1).getAsJsonObject().get("source").getAsString()).isEqualTo("LOANS");
    }

    @Test
    void deletingARunTakesEverythingStoredForIt() {
        this.service.deleteRun(11L);
        verify(this.lines).deleteByRunId(11L);
        verify(this.buckets).deleteByRunId(11L);
        verify(this.capacity).deleteByRunId(11L);
        verify(this.ladderLines, never()).deleteByRunId(any());
        verify(this.lines, never()).deleteByRunId(eq(LADDER_RUN));
    }

    private TreasuryStressData compute() {
        final TreasuryRun ladderRun = LimitFixtures.run(LADDER_RUN, RunType.LADDER, this.run.getOfficeId());
        ladderRun.setRuleSetId(RULE_SET);
        final TreasuryScenario scenario = new TreasuryScenario();
        scenario.setId(SCENARIO);
        scenario.setCode("RUN");
        scenario.setVersion(2);
        scenario.setScenarioType(ScenarioType.COMBINED);
        this.service.compute(this.run, ladderRun, scenario, 0);
        return this.service.data(this.run);
    }

    private TreasuryStressData computeAgain() {
        this.lines.findByRunIdOrderByBucketSeqAscIdAsc(11L).clear();
        this.buckets.findByRunIdOrderByBucketSeqAscIdAsc(11L).clear();
        this.capacity.findByRunIdOrderByIdAsc(11L).clear();
        return compute();
    }

    private static TreasuryStressData.Capacity item(final TreasuryStressData data, final String reference) {
        return data.capacity().stream().filter(c -> c.reference().equals(reference)).findFirst().orElseThrow();
    }

    private TreasuryAssetClassRule assetClass(final String code, final String kinds, final String haircut) {
        final TreasuryAssetClassRule rule = new TreasuryAssetClassRule();
        rule.setRuleSetId(RULE_SET);
        rule.setCode(code);
        rule.setLabel(code);
        rule.setLiquid(true);
        rule.setInstrumentKinds(kinds);
        rule.setHaircut(new BigDecimal(haircut));
        this.classes.add(rule);
        return rule;
    }

    private TreasuryDeal bond(final String amount, final DealClassification classification) {
        return deal(InstrumentKind.GOVERNMENT_BOND, amount, classification, 700);
    }

    private TreasuryDeal deal(final InstrumentKind kind, final String amount, final DealClassification classification, final int daysLeft) {
        final TreasuryDeal deal = new TreasuryDeal();
        deal.setId(100L + this.settled.size());
        deal.setDealTypeId((long) kind.ordinal());
        deal.setOfficeId(1L);
        deal.setCurrencyCode("UGX");
        deal.setAmount(new BigDecimal(amount));
        deal.setConsideration(new BigDecimal(amount));
        deal.setAccruedInterestPurchased(BigDecimal.ZERO);
        deal.setPremium(BigDecimal.ZERO);
        deal.setDiscount(BigDecimal.ZERO);
        deal.setClassification(classification);
        deal.setStatus(DealStatus.SETTLED);
        deal.setValueDate(AS_OF.minusDays(30));
        deal.setMaturityDate(AS_OF.plusDays(daysLeft));
        this.settled.add(deal);
        return deal;
    }

    private void ladder(final int seq, final String bucket, final LadderSourceCode source, final Long product, final String contractual,
            final String behavioural) {
        final TreasuryRunLine line = new TreasuryRunLine();
        line.setBucketSeq(seq);
        line.setBucketCode(bucket);
        line.setSource(source);
        line.setLineCode("LINE");
        line.setProductId(product);
        line.setContractual(new BigDecimal(contractual));
        line.setBehavioural(new BigDecimal(behavioural));
        this.ladder.add(line);
    }

    private static TreasuryFundingLine line(final long id, final String amount, final int days, final FundingSourceType type) {
        final TreasuryFundingLine line = new TreasuryFundingLine();
        line.setId(id);
        line.setCode("F" + id);
        line.setName("Line " + id);
        line.setSourceType(type);
        line.setCurrencyCode("UGX");
        line.setCommittedAmount(new BigDecimal(amount));
        line.setDrawnAmount(BigDecimal.ZERO);
        line.setDaysToAccess(days);
        line.setStatus(FundingLineStatus.ACTIVE);
        line.setIncludeInCapacity(true);
        return line;
    }

    private void shock(final ShockType type, final String label, final String factor, final LadderSourceCode source, final String bucket) {
        this.shocks.add(new Shock(type, label, source, null, null, bucket, ShockSide.BOTH, new BigDecimal(factor), null, null, null));
    }

    private void haircut(final String assetClass, final String percent) {
        this.shocks.add(new Shock(ShockType.HAIRCUT_LIQUID_ASSET, "Haircut", null, null, null, null, null, new BigDecimal(percent),
                assetClass, null, null));
    }
}
