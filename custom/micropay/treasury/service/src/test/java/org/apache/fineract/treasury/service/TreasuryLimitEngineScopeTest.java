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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.domain.TreasuryBreachCommentRepository;
import org.apache.fineract.treasury.domain.TreasuryBreachRepository;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluation;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluationLineRepository;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluationRepository;
import org.apache.fineract.treasury.domain.TreasuryLimitRepository;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.limits.EvaluationContext;
import org.apache.fineract.treasury.limits.LimitEvaluator;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.limits.LimitMetric;
import org.apache.fineract.treasury.limits.LimitScopeType;
import org.apache.fineract.treasury.limits.LimitStatus;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/** Which runs an evaluation reads, and the nightly evaluation of every currency and office with a limit. */
class TreasuryLimitEngineScopeTest {

    private final TreasuryLimitRepository limits = mock(TreasuryLimitRepository.class);
    private final TreasuryLimitEvaluationRepository evaluations = mock(TreasuryLimitEvaluationRepository.class);
    private final TreasuryRunRepository runs = mock(TreasuryRunRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final AppUserRepositoryWrapper users = mock(AppUserRepositoryWrapper.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final LimitEvaluator evaluator = mock(LimitEvaluator.class);
    private final List<EvaluationContext> observed = new ArrayList<>();
    private final List<TreasuryLimitEvaluation> stored = new ArrayList<>();
    private TreasuryLimitEngine engine;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LimitFixtures.AS_OF)));
        when(this.evaluator.metric()).thenReturn(LimitMetric.ACCOUNT_BALANCE);
        when(this.evaluator.observe(any(), any())).thenAnswer(call -> {
            this.observed.add(call.getArgument(1));
            return List.of();
        });
        when(this.evaluations.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryLimitEvaluation evaluation = call.getArgument(0);
            if (evaluation.getId() == null) {
                evaluation.setId(500L + this.stored.size());
                this.stored.add(evaluation);
            }
            return evaluation;
        });
        final AppUser system = mock(AppUser.class);
        when(system.getId()).thenReturn(2L);
        when(this.users.fetchSystemUser()).thenReturn(system);
        this.engine = new TreasuryLimitEngine(List.of(this.evaluator), this.limits, mock(TreasuryBreachRepository.class),
                mock(TreasuryBreachCommentRepository.class), this.evaluations, mock(TreasuryLimitEvaluationLineRepository.class), this.runs,
                this.lookup, mock(TreasuryBreachNotifier.class), this.users, this.transactions, mock(TreasuryCfpService.class));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theLatestLadderAndRatiosOfTheScope() {
        final TreasuryRun older = LimitFixtures.run(10L, RunType.LADDER, null);
        final TreasuryRun ladder = LimitFixtures.run(12L, RunType.LADDER, null);
        final TreasuryRun officeLadder = LimitFixtures.run(14L, RunType.LADDER, 3L);
        final TreasuryRun ratios = LimitFixtures.run(13L, RunType.RATIOS, null);
        when(this.runs.findByAsOfDateAndCurrencyCode(LimitFixtures.AS_OF, "UGX")).thenReturn(List.of(ladder, older, officeLadder, ratios));
        final EvaluationContext institution = this.engine.contextFor(LimitFixtures.AS_OF, "UGX", null);
        assertThat(institution.ladderRun()).isSameAs(ladder);
        assertThat(institution.ratiosRun()).isSameAs(ratios);
        final EvaluationContext office = this.engine.contextFor(LimitFixtures.AS_OF, "UGX", 3L);
        assertThat(office.ladderRun()).isSameAs(officeLadder);
        assertThat(office.ratiosRun()).isNull();
    }

    @Test
    void aRunIsReadWithTheRunsItBelongsWith() {
        final TreasuryRun ladder = LimitFixtures.run(10L, RunType.LADDER, null);
        final TreasuryRun ratios = LimitFixtures.run(11L, RunType.RATIOS, null);
        ratios.setSourceRunId(10L);
        final TreasuryRun report = LimitFixtures.run(12L, RunType.RETURN, null);
        report.setSourceRunId(11L);
        final TreasuryRun stress = LimitFixtures.run(13L, RunType.STRESS, null);
        stress.setSourceRunId(10L);
        when(this.runs.findBySourceRunId(10L)).thenReturn(List.of(ratios, stress));
        when(this.runs.findById(10L)).thenReturn(Optional.of(ladder));
        when(this.runs.findById(11L)).thenReturn(Optional.of(ratios));
        for (final TreasuryRun run : List.of(ladder, ratios, report)) {
            final EvaluationContext context = this.engine.contextFor(run);
            assertThat(context.ladderRun()).as("%s", run.getRunType()).isSameAs(ladder);
            assertThat(context.ratiosRun()).as("%s", run.getRunType()).isSameAs(ratios);
        }
        final EvaluationContext context = this.engine.contextFor(stress);
        assertThat(context.ladderRun()).isNull();
        assertThat(context.ratiosRun()).isNull();
    }

    @Test
    void theJobEvaluatesTheInstitutionAndEachOfficeWithALimit() {
        final TreasuryLimit institution = LimitFixtures.own(1L, LimitMetric.ACCOUNT_BALANCE);
        final TreasuryLimit office = LimitFixtures.own(2L, LimitMetric.ACCOUNT_BALANCE);
        office.setScopeType(LimitScopeType.OFFICE);
        office.setScopeId(3L);
        office.setCurrencyCode("UGX");
        when(this.limits.findByStatusOrderByCodeAsc(LimitStatus.ACTIVE)).thenReturn(List.of(institution, office));
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("UGX", "USD"));

        assertThat(this.engine.evaluateBusinessDate()).as("nothing is stored for the office in dollars").isEqualTo(3);
        assertThat(this.observed).extracting(c -> c.currencyCode() + " " + c.officeId()).containsExactly("UGX null", "UGX 3", "USD null");
        assertThat(this.stored).allSatisfy(e -> {
            assertThat(e.getCreatedBy()).isEqualTo(2L);
            assertThat(e.getTriggerType()).isEqualTo(TreasuryLimitEngine.TRIGGER_JOB);
        });
    }

    @Test
    void aCurrencyThatFailsDoesNotStopTheOthers() {
        when(this.limits.findByStatusOrderByCodeAsc(LimitStatus.ACTIVE))
                .thenReturn(List.of(LimitFixtures.own(1L, LimitMetric.ACCOUNT_BALANCE)));
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("UGX", "USD"));
        when(this.lookup.decimalPlaces("UGX")).thenThrow(new IllegalStateException("no currency"));
        assertThat(this.engine.evaluateBusinessDate()).isEqualTo(1);
        assertThat(this.observed).extracting(EvaluationContext::currencyCode).containsExactly("USD");
        verify(this.transactions, times(1)).rollback(any());
    }

    @Test
    void aLimitWithoutAnEvaluatorIsSkipped() {
        when(this.limits.findByStatusOrderByCodeAsc(LimitStatus.ACTIVE)).thenReturn(List.of(LimitFixtures.own(1L, LimitMetric.RATIO)));
        final TreasuryLimitEngine.Summary summary = this.engine.evaluate(LimitFixtures.context(null, null), null, "JOB", null, 7L, false);
        assertThat(summary.limits()).isEqualTo(1);
        assertThat(summary.breachIds()).isEmpty();
        verify(this.evaluator, never()).observe(any(), any());
        verify(this.lookup, never()).decimalPlaces(anyString());
    }
}
