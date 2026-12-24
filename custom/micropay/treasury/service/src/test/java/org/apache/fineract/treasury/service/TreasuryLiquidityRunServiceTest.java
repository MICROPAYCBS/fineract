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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryRunData;
import org.apache.fineract.treasury.domain.TreasuryAssumptionSet;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluation;
import org.apache.fineract.treasury.domain.TreasuryRuleSet;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunLine;
import org.apache.fineract.treasury.domain.TreasuryRunLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.domain.TreasuryScenario;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.liquidity.Assumptions;
import org.apache.fineract.treasury.liquidity.Bucket;
import org.apache.fineract.treasury.liquidity.ConfigStatus;
import org.apache.fineract.treasury.liquidity.LadderContext;
import org.apache.fineract.treasury.liquidity.LadderFlow;
import org.apache.fineract.treasury.liquidity.LadderSource;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.treasury.serialization.TreasuryLiquidityDataValidator;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * The runs of a scope: what each is computed from, what a rerun replaces, and what is refused. The ladder has an
 * opening stock of 1,000, loans of 300 due tomorrow and savings of 1,500 leaving within the month: gaps of +1,300 then
 * -200.
 */
class TreasuryLiquidityRunServiceTest {

    private static final LocalDate AS_OF = LocalDate.of(2026, 10, 16);

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryRuleSetService ruleSets = mock(TreasuryRuleSetService.class);
    private final TreasuryAssumptionSetService assumptions = mock(TreasuryAssumptionSetService.class);
    private final TreasuryRunRepository runs = mock(TreasuryRunRepository.class);
    private final TreasuryRunLineRepository lines = mock(TreasuryRunLineRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final LadderSource source = mock(LadderSource.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final AppUserRepositoryWrapper users = mock(AppUserRepositoryWrapper.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final TreasuryRatioRunService ratios = mock(TreasuryRatioRunService.class);
    private final TreasuryLimitEngine limits = mock(TreasuryLimitEngine.class);
    private final TreasuryStressRunService stress = mock(TreasuryStressRunService.class);
    private final TreasuryScenarioService scenarios = mock(TreasuryScenarioService.class);
    private final TreasuryCfpService cfp = mock(TreasuryCfpService.class);
    private final TreasuryRepricingRunService repricing = mock(TreasuryRepricingRunService.class);
    private final TreasuryLiquidityRunService service = new TreasuryLiquidityRunService(
            new TreasuryLiquidityDataValidator(new FromJsonHelper()), this.actor, this.ruleSets, this.assumptions, this.runs, this.lines,
            this.lookup, List.of(this.source), this.jdbc, this.users, this.transactions, this.ratios, this.limits, this.stress,
            this.scenarios, this.cfp, this.repricing);
    private final TreasuryRuleSet ruleSet = new TreasuryRuleSet();
    private final List<TreasuryRun> stored = new ArrayList<>();
    private final List<TreasuryRunLine> storedLines = new ArrayList<>();
    private long nextId = 10;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, AS_OF)));
        when(this.actor.userId(any())).thenReturn(7L);
        when(this.lookup.isOrganisationCurrency(anyString())).thenAnswer(call -> List.of("UGX", "USD").contains(call.getArgument(0)));
        this.ruleSet.setId(1L);
        this.ruleSet.setCode("BOU");
        this.ruleSet.setVersion(3);
        this.ruleSet.setStatus(ConfigStatus.ACTIVE);
        when(this.ruleSets.defaultRuleSet()).thenReturn(this.ruleSet);
        when(this.ruleSets.find(1L)).thenReturn(this.ruleSet);
        when(this.ruleSets.buckets(anyLong()))
                .thenReturn(List.of(new Bucket(1, "ON", "Overnight", 0, 1), new Bucket(2, "D30", "To a month", 2, 30)));
        when(this.source.flows(any())).thenReturn(List.of(flow(LadderSourceCode.OPENING, null, "1000"),
                flow(LadderSourceCode.LOANS, AS_OF.plusDays(1), "300"), flow(LadderSourceCode.SAVINGS, AS_OF.plusDays(10), "-1500"),
                flow(LadderSourceCode.LOANS, AS_OF.plusDays(90), "50")));
        when(this.runs.findByAsOfDateAndCurrencyCode(any(), anyString())).thenAnswer(call -> this.stored.stream()
                .filter(r -> r.getAsOfDate().equals(call.getArgument(0)) && r.getCurrencyCode().equals(call.getArgument(1))).toList());
        when(this.runs.findBySourceRunId(anyLong()))
                .thenAnswer(call -> this.stored.stream().filter(r -> call.getArgument(0).equals(r.getSourceRunId())).toList());
        when(this.runs.findById(anyLong()))
                .thenAnswer(call -> this.stored.stream().filter(r -> r.getId().equals(call.getArgument(0))).findFirst());
        when(this.runs.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryRun run = call.getArgument(0);
            if (run.getId() == null) {
                run.setId(this.nextId++);
                this.stored.add(run);
            }
            return run;
        });
        org.mockito.Mockito.doAnswer(call -> this.stored.remove(call.<TreasuryRun>getArgument(0))).when(this.runs).delete(any());
        when(this.lines.save(any())).thenAnswer(call -> {
            this.storedLines.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(this.lines.findByRunIdOrderByBucketSeqAscIdAsc(anyLong()))
                .thenAnswer(call -> this.storedLines.stream().filter(l -> l.getRunId().equals(call.getArgument(0))).toList());
        when(this.limits.latestFor(anyLong())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aLadderStoresItsLinesAndTheGaps() {
        final TreasuryLimitEvaluation evaluation = new TreasuryLimitEvaluation();
        evaluation.setId(500L);
        evaluation.setBreachesCreated(1);
        evaluation.setBreachesRepeated(2);
        when(this.limits.latestFor(10L)).thenReturn(Optional.of(evaluation));
        final CommandProcessingResult result = run("ladder", "");
        assertThat(result.getResourceId()).isEqualTo(10L);
        assertThat(result.getChanges()).containsEntry("ruleSet", "BOU v3").containsEntry("limitEvaluationId", 500L)
                .containsEntry("limitBreaches", 3).containsEntry("notes", "No active assumption set: contractual flows only");

        final TreasuryRunData view = this.service.retrieveRun(10L);
        assertThat(view.opening()).isEqualByComparingTo("1000");
        assertThat(view.beyondHorizon()).isEqualByComparingTo("50");
        assertThat(view.buckets()).extracting(b -> b.net().intValueExact()).containsExactly(1300, -1500);
        assertThat(view.buckets()).extracting(b -> b.cumulativeGap().intValueExact()).containsExactly(1300, -200);
        assertThat(this.service.retrieveLines(10L)).hasSize(5);
        verify(this.limits).afterRun(this.stored.getFirst(), null, 7L);
    }

    @Test
    void aRerunTakesWhatWasComputedFromTheEarlierRunWithIt() {
        run("ladder", "");
        run("ratios", "");
        run("return", "");
        assertThat(this.stored).extracting(TreasuryRun::getRunType).containsExactly(RunType.LADDER, RunType.RATIOS, RunType.RETURN);
        assertThat(this.stored).extracting(TreasuryRun::getSourceRunId).containsExactly(null, 10L, 11L);

        run("ladder", "");
        assertThat(this.stored).extracting(TreasuryRun::getId).containsExactly(13L);
        for (final long id : List.of(10L, 11L, 12L)) {
            verify(this.lines).deleteByRunId(id);
            verify(this.ratios).deleteRun(id);
            verify(this.stress).deleteRun(id);
            verify(this.repricing).deleteRun(id);
        }
    }

    @Test
    void aReturnMakesTheRunsItRestsOn() {
        final CommandProcessingResult result = run("return", "");
        assertThat(this.stored).extracting(TreasuryRun::getRunType).containsExactly(RunType.LADDER, RunType.RATIOS, RunType.RETURN);
        assertThat(result.getChanges()).containsEntry("sourceRunId", 11L);
        verify(this.ratios).buildReturn(this.stored.get(2), this.stored.get(1));
    }

    @Test
    void theOtherScopesOfTheDateAreLeftAlone() {
        when(this.lookup.officeExists(3L)).thenReturn(true);
        run("ladder", "");
        run("ladder", ", \"officeId\": 3");
        run("ladder", ", \"officeId\": 3");
        assertThat(this.stored).extracting(TreasuryRun::getOfficeId).containsExactly(null, 3L);
        verify(this.runs, times(1)).delete(any());
    }

    @Test
    void aSubmittedReturnLocksTheScopeButASubmittedTrustReconciliationDoesNot() {
        final TreasuryRun trust = existing(RunType.TRUST_RECON);
        trust.setStatus("SUBMITTED");
        run("ladder", "");
        trust.setRunType(RunType.RETURN);
        assertRefused("locked", () -> run("ladder", ""));
        assertRefused("locked", () -> run("repricing", ""));
    }

    @Test
    void aStressTestReplacesTheSameScenarioOnly() {
        final TreasuryScenario mild = scenario(20L, "MILD");
        final TreasuryScenario severe = scenario(21L, "SEVERE");
        org.mockito.Mockito.doAnswer(call -> {
            final TreasuryRun run = call.getArgument(0);
            final TreasuryScenario scenario = call.getArgument(2);
            run.setScenarioCode(scenario.getCode());
            run.setScenarioVersion(scenario.getVersion());
            run.setSurvivalDays(new BigDecimal("12"));
            return null;
        }).when(this.stress).compute(any(), any(), any(), anyInt());
        run("stress", ", \"scenarioId\": 20");
        run("stress", ", \"scenarioId\": 21");
        final CommandProcessingResult again = run("stress", ", \"scenarioId\": 20");
        assertThat(again.getChanges()).containsEntry("scenario", "MILD v1").containsEntry("survivalDays", new BigDecimal("12"));
        assertThat(this.stored).extracting(TreasuryRun::getScenarioCode).containsExactly(null, "SEVERE", "MILD");
        verify(this.cfp, times(3)).stressRun(any(), eq(7L));
        assertThat(severe.getCode()).isEqualTo("SEVERE");

        mild.setStatus(ConfigStatus.SUPERSEDED);
        assertRefused("scenario.not.active", () -> run("stress", ", \"scenarioId\": 20"));
    }

    @Test
    void aRepricingGapWithTheSetsOfItsLadder() {
        run("ladder", "");
        this.stored.getFirst().setAssumptionSetId(30L);
        final TreasuryAssumptionSet used = assumptionSet(30L, ConfigStatus.SUPERSEDED);
        when(this.assumptions.assumptions(30L)).thenReturn(Assumptions.NONE);
        org.mockito.Mockito.doAnswer(call -> {
            call.<LadderContext>getArgument(1).warn("No rate for product 5");
            return null;
        }).when(this.repricing).compute(any(), any(), any());
        final CommandProcessingResult result = this.service
                .create(JsonCommand.from("{\"type\": \"repricing\", \"sourceRunId\": 10, \"shocks\": \"100,-100\"}"));
        assertThat(result.getChanges()).containsEntry("shocks", List.of(100, -100)).containsEntry("notes", "No rate for product 5")
                .containsEntry("sourceRunId", 10L).containsEntry("assumptionSetVersion", used.getVersion());
        run("repricing", "");
        final TreasuryRun latest = this.stored.getLast();
        assertThat(latest.getSourceRunId()).isNull();
        assertThat(latest.getAssumptionSetId()).as("none is active").isNull();
    }

    @Test
    void aSourceRunMustBeOfTheScope() {
        run("ladder", "");
        assertRefused("source.run.invalid",
                () -> this.service.create(JsonCommand.from("{\"type\": \"ratios\", \"sourceRunId\": 10, \"asOfDate\": \"2026-10-15\"}")));
        assertRefused("source.run.invalid", () -> this.service.create(JsonCommand.from("{\"type\": \"return\", \"sourceRunId\": 10}")));
        assertRefused("not.found", () -> this.service.create(JsonCommand.from("{\"type\": \"ratios\", \"sourceRunId\": 99}")));
        assertRefused("ladder.rule.set.differs", () -> run("ratios", ", \"ruleSetId\": 2"));
        assertThat(this.service.create(JsonCommand.from("{\"type\": \"ratios\", \"sourceRunId\": 10}")).getChanges())
                .containsEntry("sourceRunId", 10L);
    }

    @Test
    void whatIsRefusedBeforeARun() {
        assertRefused("future.date", () -> run("ladder", ", \"asOfDate\": \"2026-10-17\""));
        assertRefused("currency.invalid", () -> this.service.create(JsonCommand.from("{\"currencyCode\": \"ZZZ\"}")));
        assertRefused("office.not.found", () -> run("ladder", ", \"officeId\": 3"));
        this.ruleSet.setStatus(ConfigStatus.DRAFT);
        assertRefused("rule.set.not.active", () -> run("ladder", ", \"ruleSetId\": 1"));
        this.ruleSet.setStatus(ConfigStatus.ACTIVE);
        assumptionSet(30L, ConfigStatus.DRAFT);
        assertRefused("assumption.set.not.active", () -> run("ladder", ", \"assumptionSetId\": 30"));
        assertThat(this.stored).isEmpty();
    }

    @Test
    void anotherRunSavedMeanwhileIsRefusedAsConcurrent() {
        doThrow(new DataIntegrityViolationException("duplicate")).when(this.runs).saveAndFlush(any());
        assertRefused("concurrent", () -> run("ladder", ""));
        doThrow(new JpaSystemException(new IllegalStateException("violates uq_treasury_run_scope"))).when(this.runs).saveAndFlush(any());
        assertRefused("concurrent", () -> run("ladder", ""));
        doThrow(new JpaSystemException(new IllegalStateException("connection lost"))).when(this.runs).saveAndFlush(any());
        assertThatThrownBy(() -> run("ladder", "")).isInstanceOf(JpaSystemException.class);
    }

    @Test
    void theJobRunsEveryCurrencyAndGoesOnAfterAFailure() {
        final AppUser system = mock(AppUser.class);
        when(system.getId()).thenReturn(2L);
        when(this.users.fetchSystemUser()).thenReturn(system);
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("USD", "UGX"));
        when(this.lookup.decimalPlaces("USD")).thenThrow(new IllegalStateException("no currency"));
        when(this.ratios.hasRatios(1L)).thenReturn(true);
        final TreasuryScenario mild = scenario(20L, "MILD");
        when(this.scenarios.active()).thenReturn(List.of(mild));
        assertThat(this.service.runForBusinessDate()).isEqualTo(1);
        verify(this.transactions, times(1)).rollback(any());
        assertThat(this.stored).extracting(TreasuryRun::getRunType).containsExactly(RunType.LADDER, RunType.RATIOS, RunType.STRESS,
                RunType.REPRICING);
        assertThat(this.stored).allSatisfy(r -> assertThat(r.getCreatedBy()).isEqualTo(2L));

        when(this.ratios.hasRatios(1L)).thenReturn(false);
        when(this.scenarios.active()).thenReturn(List.of());
        this.service.runForBusinessDate();
        assertThat(this.stored).extracting(TreasuryRun::getRunType).containsExactly(RunType.LADDER, RunType.REPRICING);
    }

    @Test
    void aViewIsOfItsOwnTypeOfRun() {
        run("ladder", "");
        assertRefused("not.a.return", () -> this.service.retrieveReturn(10L));
        assertRefused("not.a.return", () -> this.service.retrieveReturnCsv(10L));
        assertRefused("not.a.stress.run", () -> this.service.retrieveStress(10L));
        assertRefused("not.a.repricing.run", () -> this.service.retrieveRepricing(10L));
        assertRefused("not.submittable", () -> this.service.submit(10L, JsonCommand.from("{}")));
        final TreasuryRun run = this.stored.getFirst();
        run.setRunType(RunType.STRESS);
        this.service.retrieveStress(10L);
        verify(this.stress).data(run);
        run.setRunType(RunType.REPRICING);
        this.service.retrieveRepricing(10L);
        verify(this.repricing).data(run);
        run.setRunType(RunType.RETURN);
        this.service.retrieveReturn(10L);
        verify(this.ratios).returnData(run, null);
        run.setRunType(RunType.RATIOS);
        this.service.retrieveRun(10L);
        verify(this.ratios).ratios(10L);
    }

    @Test
    void theListOfRunsIsFiltered() {
        existing(RunType.LADDER);
        when(this.jdbc.queryForList(anyString(), any(MapSqlParameterSource.class), eq(Long.class))).thenReturn(List.of(10L));
        assertThat(this.service.retrieveRuns(null, null, null, null, null)).hasSize(1);
        this.service.retrieveRuns(" ladder ", "ugx", 3L, AS_OF.minusDays(5), AS_OF);
        final ArgumentCaptor<MapSqlParameterSource> params = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(this.jdbc, times(2)).queryForList(anyString(), params.capture(), eq(Long.class));
        assertThat(params.getAllValues().getFirst().getValues()).isEmpty();
        assertThat(params.getValue().getValues()).containsEntry("type", "LADDER").containsEntry("currency", "UGX").hasSize(5);
        verify(this.runs, never()).delete(any());
    }

    private CommandProcessingResult run(final String type, final String more) {
        return this.service.create(JsonCommand.from("{\"type\": \"" + type + "\", \"currencyCode\": \"UGX\"" + more + "}"));
    }

    private TreasuryRun existing(final RunType type) {
        final TreasuryRun run = new TreasuryRun();
        run.setId(this.nextId++);
        run.setRunType(type);
        run.setAsOfDate(AS_OF);
        run.setCurrencyCode("UGX");
        run.setStatus("COMPLETED");
        this.stored.add(run);
        return run;
    }

    private TreasuryScenario scenario(final long id, final String code) {
        final TreasuryScenario scenario = new TreasuryScenario();
        scenario.setId(id);
        scenario.setCode(code);
        scenario.setVersion(1);
        scenario.setStatus(ConfigStatus.ACTIVE);
        when(this.scenarios.find(id)).thenReturn(scenario);
        return scenario;
    }

    private TreasuryAssumptionSet assumptionSet(final long id, final ConfigStatus status) {
        final TreasuryAssumptionSet set = new TreasuryAssumptionSet();
        set.setId(id);
        set.setCode("BASE");
        set.setVersion(4);
        set.setStatus(status);
        when(this.assumptions.find(id)).thenReturn(set);
        return set;
    }

    private static LadderFlow flow(final LadderSourceCode source, final LocalDate date, final String amount) {
        return LadderFlow.contractual(source, "PRINCIPAL", null, null, date, new BigDecimal(amount));
    }

    private static void assertRefused(final String code, final ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury.run." + code));
    }
}
