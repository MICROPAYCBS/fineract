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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import org.apache.fineract.treasury.data.TreasuryLimitData;
import org.apache.fineract.treasury.data.TreasuryLimitEvaluationData;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyRepository;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluation;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluationLine;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluationLineRepository;
import org.apache.fineract.treasury.domain.TreasuryLimitEvaluationRepository;
import org.apache.fineract.treasury.domain.TreasuryLimitHistory;
import org.apache.fineract.treasury.domain.TreasuryLimitHistoryRepository;
import org.apache.fineract.treasury.domain.TreasuryLimitRepository;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.limits.BreachAction;
import org.apache.fineract.treasury.limits.EvaluationContext;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.limits.LimitMetric;
import org.apache.fineract.treasury.limits.LimitScopeType;
import org.apache.fineract.treasury.limits.LimitStatus;
import org.apache.fineract.treasury.limits.LimitUnit;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.treasury.serialization.TreasuryLimitDataValidator;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Limits: every change is a version in the history, what a limit refers to must exist, and evaluations on request. */
class TreasuryLimitServiceTest {

    private static final String COVERAGE = """
            {"code": "coverage_min", "name": "Coverage", "metric": "TRUST_COVERAGE", "scopeType": "INSTITUTION", "comparison": "MIN",
             "warningLevel": 102, "hardLevel": 100, "unit": "PERCENT"}""";

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryLimitRepository limits = mock(TreasuryLimitRepository.class);
    private final TreasuryLimitHistoryRepository history = mock(TreasuryLimitHistoryRepository.class);
    private final TreasuryLimitEvaluationRepository evaluations = mock(TreasuryLimitEvaluationRepository.class);
    private final TreasuryLimitEvaluationLineRepository evaluationLines = mock(TreasuryLimitEvaluationLineRepository.class);
    private final TreasuryRunRepository runs = mock(TreasuryRunRepository.class);
    private final TreasuryCounterpartyRepository counterparties = mock(TreasuryCounterpartyRepository.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryLimitEngine engine = mock(TreasuryLimitEngine.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryLimitService service = new TreasuryLimitService(new TreasuryLimitDataValidator(new FromJsonHelper()), this.actor,
            this.limits, this.history, this.evaluations, this.evaluationLines, this.runs, this.counterparties, this.accounts, this.lookup,
            this.engine, this.jdbc);
    private final List<TreasuryLimitHistory> versions = new ArrayList<>();
    private TreasuryLimit stored;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LimitFixtures.AS_OF)));
        when(this.actor.userId(any())).thenReturn(7L);
        when(this.lookup.isOrganisationCurrency("UGX")).thenReturn(true);
        when(this.limits.saveAndFlush(any())).thenAnswer(call -> {
            this.stored = call.getArgument(0);
            this.stored.setId(4L);
            return this.stored;
        });
        when(this.limits.findById(4L)).thenAnswer(call -> Optional.ofNullable(this.stored));
        when(this.history.save(any())).thenAnswer(call -> {
            this.versions.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(this.history.findByLimitIdOrderByIdAsc(4L)).thenReturn(this.versions);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aLimitIsCreatedInactiveAndEveryChangeIsKept() {
        final CommandProcessingResult created = this.service.create(JsonCommand.from(COVERAGE));
        assertThat(created.getResourceId()).isEqualTo(4L);
        assertThat(created.getChanges()).containsEntry("code", "COVERAGE_MIN").containsEntry("version", 1).containsEntry("status",
                "INACTIVE");
        assertThat(this.stored.getCreatedBy()).isEqualTo(7L);

        this.service.activate(4L, JsonCommand.from("{}"));
        assertThat(this.stored.getStatus()).isEqualTo(LimitStatus.ACTIVE);
        assertThat(this.stored.getActivatedBy()).isEqualTo(7L);
        assertThat(this.stored.getActivatedOnDate()).isEqualTo(LimitFixtures.AS_OF);
        assertRefused("already.active", () -> this.service.activate(4L, JsonCommand.from("{}")));

        when(this.actor.userId(any())).thenReturn(8L);
        this.service.update(4L, JsonCommand.from("{\"warningLevel\": 105, \"effectiveTo\": \"2026-12-31\"}"));
        assertThat(this.stored.getLimitVersion()).isEqualTo(2);
        assertThat(this.stored.getStatus()).as("an update leaves an active limit active").isEqualTo(LimitStatus.ACTIVE);
        assertThat(this.stored.getWarningLevel()).isEqualByComparingTo("105");
        assertThat(this.stored.getHardLevel()).as("a field left out is kept").isEqualByComparingTo("100");
        assertThat(this.stored.getLastModifiedBy()).isEqualTo(8L);

        this.service.deactivate(4L, JsonCommand.from("{}"));
        assertRefused("not.active", () -> this.service.deactivate(4L, JsonCommand.from("{}")));

        final TreasuryLimitData view = this.service.retrieveOne(4L);
        assertThat(view.history()).extracting(TreasuryLimitData.History::action).containsExactly("CREATE", "ACTIVATE", "UPDATE",
                "DEACTIVATE");
        assertThat(view.history()).extracting(TreasuryLimitData.History::version).containsExactly(1, 1, 2, 2);
        assertThat(view.history()).extracting(TreasuryLimitData.History::changedBy).containsExactly(7L, 7L, 8L, 8L);
        assertThat(view.history().get(0).snapshot()).contains("\"warningLevel\":\"102\"", "\"status\":\"INACTIVE\"");
        assertThat(view.history().get(2).snapshot()).contains("\"warningLevel\":\"105\"", "\"effectiveTo\":\"2026-12-31\"",
                "\"status\":\"ACTIVE\"");
    }

    @Test
    void aFieldSentAsNullIsCleared() {
        this.service.create(JsonCommand.from(COVERAGE));
        this.service.update(4L, JsonCommand.from("{\"warningLevel\": null, \"description\": \"NPS Act s.60\"}"));
        assertThat(this.stored.getWarningLevel()).isNull();
        assertThat(this.stored.getDescription()).isEqualTo("NPS Act s.60");
    }

    @Test
    void anUpdateKeepsTheOptionalFieldsOfEveryKindOfLimit() {
        when(this.lookup.officeExists(3L)).thenReturn(true);
        when(this.jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Integer.class))).thenReturn(1);
        this.service.create(JsonCommand.from("""
                {"code": "GAP", "name": "Gap", "description": "d", "metric": "BUCKET_GAP", "metricKey": "on", "gapType": "NET",
                 "gapBasis": "TOTAL_OUTFLOWS", "scopeType": "OFFICE", "scopeId": 3, "currencyCode": "ugx", "comparison": "MIN",
                 "hardLevel": -10.50, "unit": "PERCENT", "effectiveFrom": "2026-01-01", "notifyRoleId": 9}"""));
        final String before = TreasuryLimitService.json(this.stored).toString();
        assertThat(before).contains("\"metricKey\":\"ON\"", "\"gapType\":\"NET\"", "\"scopeId\":3", "\"currencyCode\":\"UGX\"",
                "\"hardLevel\":\"-10.5\"", "\"effectiveFrom\":\"2026-01-01\"", "\"notifyRoleId\":9");
        this.service.update(4L, JsonCommand.from("{\"name\": \"Gap\"}"));
        assertThat(TreasuryLimitService.json(this.stored)).hasToString(before);

        this.service.create(JsonCommand.from("""
                {"code": "TOP", "name": "Top", "metric": "DEPOSITOR_CONCENTRATION", "topN": 20, "scopeType": "INSTITUTION",
                 "comparison": "MAX", "hardLevel": 40, "unit": "PERCENT"}"""));
        this.service.update(4L, JsonCommand.from("{\"hardLevel\": 45}"));
        assertThat(this.stored.getTopN()).isEqualTo(20);

        this.service.create(JsonCommand.from("""
                {"code": "OWN", "name": "Own", "metric": "RATIO", "metricKey": "LCR", "scopeType": "INSTITUTION", "useOwnLevels": true}"""));
        this.service.update(4L, JsonCommand.from("{\"name\": \"Own levels\"}"));
        assertThat(this.stored.isUseOwnLevels()).isTrue();
        assertThat(this.stored.getHardLevel()).isNull();
        assertThat(this.stored.getUnit()).isEqualTo(LimitUnit.PERCENT);
    }

    @Test
    void whatALimitRefersToMustExist() {
        when(this.limits.findByCode("COVERAGE_MIN")).thenReturn(Optional.of(new TreasuryLimit()));
        assertRefused("code.exists", () -> this.service.create(JsonCommand.from(COVERAGE)));
        when(this.limits.findByCode("COVERAGE_MIN")).thenReturn(Optional.empty());
        assertRefused("currency.invalid", () -> this.service.create(balance("\"scopeType\": \"INSTITUTION\"", "ZZZ")));
        assertRefused("office.not.found", () -> this.service.create(balance("\"scopeType\": \"OFFICE\", \"scopeId\": 3", "UGX")));
        assertRefused("account.not.found", () -> this.service.create(balance("\"scopeType\": \"ACCOUNT\", \"scopeId\": 5", "UGX")));
        final TreasuryAccount dollars = new TreasuryAccount();
        dollars.setCode("NOSTRO");
        dollars.setCurrencyCode("USD");
        when(this.accounts.findById(5L)).thenReturn(Optional.of(dollars));
        assertRefused("account.currency.differs", () -> this.service.create(balance("\"scopeType\": \"ACCOUNT\", \"scopeId\": 5", "UGX")));
        assertRefused("counterparty.not.found", () -> this.service.create(JsonCommand.from("""
                {"code": "CP", "name": "CP", "metric": "COUNTERPARTY_EXPOSURE", "scopeType": "COUNTERPARTY", "scopeId": 6,
                 "useOwnLevels": true}""")));
        when(this.jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Integer.class))).thenReturn(0);
        assertRefused("role.not.found",
                () -> this.service.create(balance("\"notifyRoleId\": 9, \"scopeType\": \"INSTITUTION\"", "UGX")));
        assertRefused("not.found", () -> this.service.retrieveOne(99L));
        verify(this.limits, never()).saveAndFlush(any());
        assertThat(this.versions).isEmpty();
    }

    @Test
    void theListIsFilteredByStatusAndMetric() {
        final TreasuryLimit ratio = LimitFixtures.own(1L, LimitMetric.RATIO);
        final TreasuryLimit gap = LimitFixtures.own(2L, LimitMetric.BUCKET_GAP);
        gap.setStatus(LimitStatus.INACTIVE);
        when(this.limits.findAllByOrderByCodeAsc()).thenReturn(List.of(ratio, gap));
        assertThat(this.service.retrieveAll(null, null)).hasSize(2);
        assertThat(this.service.retrieveAll(" active ", null)).extracting(TreasuryLimitData::id).containsExactly(1L);
        assertThat(this.service.retrieveAll(null, "bucket_gap")).extracting(TreasuryLimitData::id).containsExactly(2L);
        assertThat(this.service.retrieveAll("ACTIVE", "BUCKET_GAP")).isEmpty();
    }

    @Test
    void anEvaluationOfARunMustBeOfItsOwnScope() {
        final TreasuryRun run = LimitFixtures.run(13L, RunType.LADDER, null);
        when(this.runs.findById(13L)).thenReturn(Optional.of(run));
        final EvaluationContext context = LimitFixtures.context(run, null);
        when(this.engine.contextFor(run)).thenReturn(context);
        when(this.engine.evaluate(any(), any(), anyString(), any(), any(), anyBoolean()))
                .thenReturn(new TreasuryLimitEngine.Summary(500L, 5, 1, 2, 3, 4, 6, List.of(100L)));
        assertRefused("run.not.found", () -> this.service.evaluate(JsonCommand.from("{\"runId\": 14}")));
        for (final String other : List.of("\"asOfDate\": \"2026-10-15\"", "\"currencyCode\": \"USD\"", "\"officeId\": 3")) {
            assertRefused("run.scope.differs", () -> this.service.evaluate(JsonCommand.from("{\"runId\": 13, " + other + "}")));
        }

        final CommandProcessingResult result = this.service
                .evaluate(JsonCommand.from("{\"runId\": 13, \"asOfDate\": \"2026-10-16\", \"currencyCode\": \"ugx\"}"));
        verify(this.engine).evaluate(eq(context), isNull(), eq(TreasuryLimitEngine.TRIGGER_MANUAL), eq(13L), eq(7L), eq(true));
        assertThat(result.getResourceId()).isEqualTo(500L);
        assertThat(result.getChanges()).containsEntry("ladderRunId", 13L).containsEntry("ratiosRunId", null).containsEntry("limits", 5)
                .containsEntry("breachesCreated", 1).containsEntry("breachesEscalated", 2).containsEntry("breachesRepeated", 3)
                .containsEntry("breachesCleared", 4).containsEntry("usersNotified", 6).containsEntry("breachIds", List.of(100L));
    }

    @Test
    void anEvaluationOfADateDefaultsToTheBusinessDate() {
        when(this.engine.contextFor(any(LocalDate.class), anyString(), any())).thenReturn(LimitFixtures.context(null, null));
        when(this.engine.evaluate(any(), any(), anyString(), any(), any(), anyBoolean())).thenReturn(TreasuryLimitEngine.Summary.NONE);
        assertRefused("future.date",
                () -> this.service.evaluate(JsonCommand.from("{\"currencyCode\": \"UGX\", \"asOfDate\": \"2026-10-17\"}")));
        assertRefused("currency.invalid", () -> this.service.evaluate(JsonCommand.from("{\"currencyCode\": \"ZZZ\"}")));
        assertRefused("office.not.found", () -> this.service.evaluate(JsonCommand.from("{\"currencyCode\": \"UGX\", \"officeId\": 3}")));
        verify(this.engine, never()).evaluate(any(), any(), anyString(), any(), any(), anyBoolean());

        this.service.evaluate(JsonCommand.from("{\"currencyCode\": \"UGX\"}"));
        verify(this.engine).contextFor(LimitFixtures.AS_OF, "UGX", null);
        when(this.lookup.officeExists(3L)).thenReturn(true);
        this.service.evaluate(JsonCommand.from("{\"currencyCode\": \"UGX\", \"officeId\": 3, \"asOfDate\": \"2026-10-01\"}"));
        verify(this.engine).contextFor(LocalDate.of(2026, 10, 1), "UGX", 3L);
    }

    @Test
    void storedEvaluationsWithTheirLines() {
        final TreasuryLimitEvaluation evaluation = new TreasuryLimitEvaluation();
        evaluation.setId(500L);
        evaluation.setAsOfDate(LimitFixtures.AS_OF);
        evaluation.setCurrencyCode("UGX");
        evaluation.setLimitsEvaluated(2);
        when(this.evaluations.findById(500L)).thenReturn(Optional.of(evaluation));
        final TreasuryLimitEvaluationLine line = new TreasuryLimitEvaluationLine();
        line.setSequenceNumber(1);
        line.setLimitCode("L1");
        line.setMetric(LimitMetric.RATIO);
        line.setScopeType(LimitScopeType.INSTITUTION);
        line.setUnit(LimitUnit.PERCENT);
        line.setAction(BreachAction.NONE);
        line.setObservedValue(new BigDecimal("81"));
        when(this.evaluationLines.findByEvaluationIdOrderBySequenceNumberAsc(500L)).thenReturn(List.of(line));
        when(this.jdbc.queryForList(anyString(), any(MapSqlParameterSource.class), eq(Long.class))).thenReturn(List.of(500L));

        final TreasuryLimitEvaluationData one = this.service.retrieveEvaluation(500L);
        assertThat(one.lines()).singleElement().satisfies(l -> {
            assertThat(l.observedValue()).isEqualByComparingTo("81");
            assertThat(l.level()).isNull();
            assertThat(l.action()).isEqualTo("NONE");
        });
        assertRefused("evaluation.not.found", () -> this.service.retrieveEvaluation(501L));

        assertThat(this.service.retrieveEvaluations(" ugx ", 3L, LocalDate.of(2026, 10, 1), LimitFixtures.AS_OF)).singleElement()
                .satisfies(e -> assertThat(e.lines()).as("the list leaves the lines out").isEmpty());
        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<MapSqlParameterSource> params = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(this.jdbc).queryForList(sql.capture(), params.capture(), eq(Long.class));
        assertThat(sql.getValue()).contains("currency_code = :currency", "office_id = :officeId", "as_of_date >= :from",
                "as_of_date <= :to");
        assertThat(params.getValue().getValues()).containsEntry("currency", "UGX").containsEntry("officeId", 3L).hasSize(4);
    }

    private static JsonCommand balance(final String scope, final String currency) {
        return JsonCommand.from("{\"code\": \"BAL\", \"name\": \"Balance\", \"metric\": \"ACCOUNT_BALANCE\", \"comparison\": \"MIN\", "
                + "\"hardLevel\": 1, \"unit\": \"AMOUNT\", \"currencyCode\": \"" + currency + "\", " + scope + "}");
    }

    private static void assertRefused(final String code, final ThrowingCallable action) {
        final String full = "error.msg.treasury.limit." + code;
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo(full));
    }
}
