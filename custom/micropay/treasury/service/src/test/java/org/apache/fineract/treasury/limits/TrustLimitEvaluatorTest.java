/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.limits;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.domain.TreasuryRunTrust;
import org.apache.fineract.treasury.domain.TreasuryRunTrustLine;
import org.apache.fineract.treasury.domain.TreasuryRunTrustLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunTrustRepository;
import org.apache.fineract.treasury.trust.TrustAssetType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Coverage at least 100%, no shortfall, and at most 20% of e-money at one institution, from the latest reconciliation.
 */
class TrustLimitEvaluatorTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TreasuryRunTrustRepository trusts = mock(TreasuryRunTrustRepository.class);
    private final TreasuryRunTrustLineRepository lines = mock(TreasuryRunTrustLineRepository.class);
    private final LimitEvaluator coverage = new TrustCoverageLimitEvaluator(this.jdbc, this.trusts, this.lines);
    private final LimitEvaluator shortfall = new TrustShortfallLimitEvaluator(this.jdbc, this.trusts, this.lines);
    private final LimitEvaluator concentration = new TrustBankConcentrationLimitEvaluator(this.jdbc, this.trusts, this.lines);
    private final TreasuryLimit coverageLimit = LimitFixtures.limit(1L, LimitMetric.TRUST_COVERAGE, LimitComparison.MIN, "102", "100",
            LimitUnit.PERCENT);
    private final TreasuryLimit shortfallLimit = LimitFixtures.limit(2L, LimitMetric.TRUST_SHORTFALL, LimitComparison.MAX, null, "0",
            LimitUnit.AMOUNT);
    private final TreasuryLimit concentrationLimit = LimitFixtures.limit(3L, LimitMetric.TRUST_BANK_CONCENTRATION, LimitComparison.MAX,
            "18", "20", LimitUnit.PERCENT);
    private final TreasuryRunTrust trust = new TreasuryRunTrust();

    @BeforeEach
    void setUp() {
        this.trust.setRunId(70L);
        this.trust.setEmoneyTotal(new BigDecimal("1000000000"));
        this.trust.setEligibleTotal(new BigDecimal("990000000"));
        this.trust.setCoveragePercent(new BigDecimal("99.0000"));
        this.trust.setShortfall(new BigDecimal("10000000"));
        this.trust.setConcentrationApplies(true);
        when(this.jdbc.queryForList(anyString(), eq(Long.class), eq("UGX"), eq(LimitFixtures.AS_OF))).thenReturn(List.of(70L));
        when(this.trusts.findByRunId(70L)).thenReturn(Optional.of(this.trust));
    }

    @Test
    void coverageAndShortfallOfTheLatestReconciliation() {
        final Observation covered = observe(this.coverage, this.coverageLimit).getFirst();
        assertThat(covered.value()).isEqualByComparingTo("99");
        assertThat(covered.level()).isEqualTo(LimitLevel.HARD);
        assertThat(covered.sourceId()).isEqualTo(70L);
        assertThat(covered.detail()).contains("990000000", "1000000000");
        assertThat(observe(this.shortfall, this.shortfallLimit).getFirst().level()).isEqualTo(LimitLevel.HARD);

        this.trust.setCoveragePercent(new BigDecimal("101"));
        this.trust.setShortfall(BigDecimal.ZERO);
        assertThat(observe(this.coverage, this.coverageLimit).getFirst().level()).isEqualTo(LimitLevel.WARNING);
        assertThat(observe(this.shortfall, this.shortfallLimit).getFirst().level()).isNull();
    }

    @Test
    void nothingToCompareWithoutEMoneyOrAReconciliation() {
        this.trust.setCoveragePercent(null);
        final Observation none = observe(this.coverage, this.coverageLimit).getFirst();
        assertThat(none.value()).isNull();
        assertThat(none.level()).isNull();

        when(this.jdbc.queryForList(anyString(), eq(Long.class), eq("UGX"), eq(LimitFixtures.AS_OF))).thenReturn(List.of());
        assertThat(observe(this.shortfall, this.shortfallLimit)).singleElement().satisfies(o -> {
            assertThat(o.value()).isNull();
            assertThat(o.detail()).isEqualTo("No trust reconciliation on or before 2026-10-16");
        });
    }

    @Test
    void anOfficeHasNoTrust() {
        final EvaluationContext office = new EvaluationContext(LimitFixtures.AS_OF, "UGX", 3L, null, null, 2);
        assertThat(this.coverage.observe(this.coverageLimit, office)).isEmpty();
    }

    @Test
    void whatEachInstitutionHoldsDemandAndTermDepositsTogether() {
        final TreasuryRunTrustLine emoney = new TreasuryRunTrustLine();
        emoney.setLineType("EMONEY");
        emoney.setAmount(new BigDecimal("1000000000"));
        when(this.lines.findByRunIdOrderByIdAsc(70L))
                .thenReturn(List.of(emoney, asset(TrustAssetType.DEMAND_DEPOSIT, 7L, "Bank A", "150000000"),
                        asset(TrustAssetType.TERM_DEPOSIT, 7L, "Bank A", "60000000"),
                        asset(TrustAssetType.DEMAND_DEPOSIT, 8L, "Bank B", "190000000"),
                        asset(TrustAssetType.DEMAND_DEPOSIT, null, null, "10000000"),
                        asset(TrustAssetType.TREASURY_BILL, null, "Government of Uganda", "580000000")));

        final List<Observation> observed = observe(this.concentration, this.concentrationLimit);
        assertThat(observed).as("the bills are at no institution").extracting(Observation::subjectId).containsExactly(7L, 8L, null);
        assertThat(observed).extracting(Observation::level).containsExactly(LimitLevel.HARD, LimitLevel.WARNING, null);
        assertThat(observed.getFirst().value()).isEqualByComparingTo("21");
        assertThat(observed.getFirst().subjectType()).isEqualTo(LimitScopeType.COUNTERPARTY);
        assertThat(observed.getLast().subjectLabel()).isEqualTo("Institution not set, UGX");

        this.trust.setConcentrationApplies(false);
        assertThat(observe(this.concentration, this.concentrationLimit)).allSatisfy(o -> {
            assertThat(o.level()).isNull();
            assertThat(o.value()).isNotNull();
            assertThat(o.detail()).contains("the limit does not apply");
        });

        this.trust.setEmoneyTotal(BigDecimal.ZERO);
        assertThat(observe(this.concentration, this.concentrationLimit)).allSatisfy(o -> assertThat(o.value()).isNull());
    }

    private static List<Observation> observe(final LimitEvaluator evaluator, final TreasuryLimit limit) {
        assertThat(evaluator.metric()).isEqualTo(limit.getMetric());
        return evaluator.observe(limit, LimitFixtures.context(null, null));
    }

    private static TreasuryRunTrustLine asset(final TrustAssetType type, final Long institution, final String name, final String amount) {
        final TreasuryRunTrustLine line = new TreasuryRunTrustLine();
        line.setLineType("ASSET");
        line.setAssetType(type);
        line.setInstitutionId(institution);
        line.setInstitutionName(name);
        line.setAmount(new BigDecimal(amount));
        return line;
    }
}
