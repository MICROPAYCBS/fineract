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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryCfpActivationData;
import org.apache.fineract.treasury.data.TreasuryCfpSummaryData;
import org.apache.fineract.treasury.data.TreasuryCfpTriggerData;
import org.apache.fineract.treasury.domain.TreasuryBreach;
import org.apache.fineract.treasury.domain.TreasuryCfpAction;
import org.apache.fineract.treasury.domain.TreasuryCfpActionRepository;
import org.apache.fineract.treasury.domain.TreasuryCfpActivation;
import org.apache.fineract.treasury.domain.TreasuryCfpActivationAction;
import org.apache.fineract.treasury.domain.TreasuryCfpActivationActionRepository;
import org.apache.fineract.treasury.domain.TreasuryCfpActivationRepository;
import org.apache.fineract.treasury.domain.TreasuryCfpTrigger;
import org.apache.fineract.treasury.domain.TreasuryCfpTriggerRepository;
import org.apache.fineract.treasury.domain.TreasuryFundingLine;
import org.apache.fineract.treasury.domain.TreasuryFundingLineRepository;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.domain.TreasuryLimitRepository;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.domain.TreasuryRunStressBucket;
import org.apache.fineract.treasury.domain.TreasuryRunStressBucketRepository;
import org.apache.fineract.treasury.limits.LimitComparison;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.limits.LimitLevel;
import org.apache.fineract.treasury.limits.LimitMetric;
import org.apache.fineract.treasury.limits.LimitScopeType;
import org.apache.fineract.treasury.limits.LimitUnit;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.treasury.serialization.TreasuryStressDataValidator;
import org.apache.fineract.treasury.stress.ActivationStatus;
import org.apache.fineract.treasury.stress.FundingLineStatus;
import org.apache.fineract.treasury.stress.FundingSourceType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * The contingency funding plan: what opens an activation, once per event, who is told, and how it is worked through.
 */
class TreasuryCfpServiceTest {

    private static final long USER = 7L;

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryCfpTriggerRepository triggers = mock(TreasuryCfpTriggerRepository.class);
    private final TreasuryCfpActionRepository actions = mock(TreasuryCfpActionRepository.class);
    private final TreasuryCfpActivationRepository activations = mock(TreasuryCfpActivationRepository.class);
    private final TreasuryCfpActivationActionRepository activationActions = mock(TreasuryCfpActivationActionRepository.class);
    private final TreasuryFundingLineRepository fundingLines = mock(TreasuryFundingLineRepository.class);
    private final TreasuryLimitRepository limits = mock(TreasuryLimitRepository.class);
    private final TreasuryRunRepository runs = mock(TreasuryRunRepository.class);
    private final TreasuryRunStressBucketRepository buckets = mock(TreasuryRunStressBucketRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryBreachNotifier notifier = mock(TreasuryBreachNotifier.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryCfpService service = new TreasuryCfpService(new TreasuryStressDataValidator(new FromJsonHelper()), this.actor,
            this.triggers, this.actions, this.activations, this.activationActions, this.fundingLines, this.limits, this.runs, this.buckets,
            this.lookup, this.notifier, this.jdbc);
    private List<TreasuryFundingLine> lines;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(USER);
        final List<TreasuryCfpTrigger> storedTriggers = StoredEntities.keep(this.triggers);
        when(this.triggers.findByCode(anyString()))
                .thenAnswer(call -> storedTriggers.stream().filter(t -> t.getCode().equals(call.getArgument(0))).findFirst());
        when(this.triggers.findAllByOrderByCodeAsc()).thenReturn(storedTriggers);
        when(this.triggers.findByStatusAndConditionType(any(), any())).thenAnswer(call -> storedTriggers.stream()
                .filter(t -> t.getStatus() == call.getArgument(0) && t.getConditionType() == call.getArgument(1)).toList());
        final List<TreasuryCfpAction> storedActions = StoredEntities.keep(this.actions);
        when(this.actions.findByTriggerIdOrderBySequenceNumberAsc(any()))
                .thenAnswer(call -> storedActions.stream().filter(a -> a.getTriggerId().equals(call.getArgument(0))).toList());
        doAnswer(call -> storedActions.removeIf(a -> a.getTriggerId().equals(call.getArgument(0)))).when(this.actions)
                .deleteByTriggerId(any());
        final List<TreasuryCfpActivation> storedActivations = StoredEntities.keep(this.activations);
        when(this.activations.findByTriggerIdAndStatus(any(), any())).thenAnswer(call -> storedActivations.stream()
                .filter(a -> a.getTriggerId().equals(call.getArgument(0)) && a.getStatus() == call.getArgument(1)).toList());
        when(this.activations.findAllByOrderByIdDesc()).thenAnswer(call -> storedActivations.reversed());
        final List<TreasuryCfpActivationAction> storedSteps = StoredEntities.keep(this.activationActions);
        when(this.activationActions.findByActivationIdOrderBySequenceNumberAsc(any()))
                .thenAnswer(call -> storedSteps.stream().filter(a -> a.getActivationId().equals(call.getArgument(0))).toList());
        this.lines = StoredEntities.keep(this.fundingLines);
        when(this.fundingLines.findAllByOrderByCodeAsc()).thenReturn(this.lines);
        when(this.limits.existsById(4L)).thenReturn(true);
        when(this.jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Integer.class)))
                .thenAnswer(call -> ((Long) call.<MapSqlParameterSource>getArgument(1).getValue("id")) < 900 ? 1 : 0);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    // ---------- triggers ----------

    @Test
    void aTriggerIsCreatedInactiveWithItsActionsInOrder() {
        final CommandProcessingResult created = this.service.createTrigger(command("""
                {"code": "survival", "name": "Survival", "conditionType": "SURVIVAL_BELOW", "survivalDays": 30, "scenarioCode": "run",
                 "stage": "ALERT", "notifyRoleId": 2, "description": "Below a month",
                 "actions": [{"description": "Draw the line", "ownerUserId": 41}, {"description": "Convene ALCO", "ownerRoleId": 3}]}"""));
        assertThat(created.getChanges()).containsEntry("code", "SURVIVAL").containsEntry("status", "INACTIVE").containsEntry("actions", 2);
        final TreasuryCfpTriggerData trigger = this.service.retrieveTrigger(created.getResourceId());
        assertThat(trigger.scenarioCode()).isEqualTo("RUN");
        assertThat(trigger.survivalDays()).isEqualByComparingTo("30");
        assertThat(trigger.level()).as("only for breaches").isNull();
        assertThat(trigger.actions()).extracting(TreasuryCfpTriggerData.Action::seq).containsExactly(1, 2);
        assertThat(this.service.retrieveTriggers()).containsExactly(trigger);
        assertRefused("cfp.trigger.code.exists", () -> manual("survival"));
    }

    @Test
    void anUpdateIsLaidOverTheTriggerAndTheActionsSentReplaceItsOwn() {
        this.lines.add(line(5L, "COMMITTED", FundingSourceType.COMMITTED_LINE_RECEIVED, "100", 1));
        final Long id = this.service.createTrigger(command("""
                {"code": "B", "name": "Breach", "conditionType": "LIMIT_BREACH", "limitId": 4, "level": "HARD", "stage": "WATCH",
                 "notifyRoleId": 2, "description": "First", "actions":
                 [{"description": "Draw", "ownerRoleId": 3, "ownerUserId": 41, "fundingLineId": 5}, {"description": "Tell the board"}]}"""))
                .getResourceId();
        this.service.updateTrigger(id, command("{\"stage\": \"CRISIS\", \"description\": null}"));
        TreasuryCfpTriggerData trigger = this.service.retrieveTrigger(id);
        assertThat(trigger.stage()).isEqualTo("CRISIS");
        assertThat(trigger.description()).isNull();
        assertThat(trigger.limitId()).isEqualTo(4L);
        assertThat(trigger.level()).isEqualTo("HARD");
        assertThat(trigger.notifyRoleId()).isEqualTo(2L);
        assertThat(trigger.actions()).hasSize(2);
        assertThat(trigger.actions().getFirst().fundingLineId()).isEqualTo(5L);
        assertThat(trigger.actions().getFirst().ownerUserId()).isEqualTo(41L);

        this.service.updateTrigger(id,
                command("{\"limitId\": null, \"metric\": \"RATIO\", \"actions\": [{\"description\": \"Only this\"}]}"));
        trigger = this.service.retrieveTrigger(id);
        assertThat(trigger.limitId()).isNull();
        assertThat(trigger.metric()).isEqualTo("RATIO");
        assertThat(trigger.actions()).extracting(TreasuryCfpTriggerData.Action::description).containsExactly("Only this");
    }

    @Test
    void whatATriggerRefersToMustExist() {
        assertRefused("cfp.limit.not.found", () -> this.service.createTrigger(command(
                "{\"code\": \"B\", \"name\": \"B\", \"conditionType\": \"LIMIT_BREACH\", \"limitId\": 999, \"stage\": \"WATCH\"}")));
        assertRefused("cfp.role.not.found", () -> manual("A", "{\"description\": \"d\", \"ownerRoleId\": 999}"));
        assertRefused("cfp.owner.not.found", () -> manual("A", "{\"description\": \"d\", \"ownerUserId\": 999}"));
        assertRefused("cfp.funding.line.not.found", () -> manual("A", "{\"description\": \"d\", \"fundingLineId\": 999}"));
        assertThat(this.service.retrieveTriggers()).isEmpty();
        assertRefused("cfp.trigger.not.found", () -> this.service.retrieveTrigger(99L));
        assertRefused("cfp.activation.not.found", () -> this.service.retrieveActivation(99L));
    }

    @Test
    void onlyAnActiveTriggerCanBeFiredByHand() {
        final Long id = manual("BY_HAND");
        assertRefused("cfp.trigger.not.active", () -> this.service.fire(id, command("{}")));
        assertRefused("cfp.trigger.not.active", () -> this.service.activateTrigger(id, command("{}"), false));
        this.service.activateTrigger(id, command("{}"), true);
        assertRefused("cfp.trigger.already.active", () -> this.service.activateTrigger(id, command("{}"), true));

        this.service.fire(id, command("{}"));
        this.service.fire(id, command("{\"note\": \"Rumours\"}"));
        assertThat(this.service.retrieveActivations(null)).extracting(TreasuryCfpActivationData::detail).containsExactly("Rumours",
                "Declared by hand");
        final TreasuryCfpActivationData first = this.service.retrieveActivation(1L);
        assertThat(first.sourceType()).isEqualTo("MANUAL");
        assertThat(first.asOfDate()).isEqualTo(LimitFixtures.AS_OF);
        assertThat(first.openedBy()).isEqualTo(USER);
    }

    @Test
    void theOwnersAreToldOnceEach() {
        when(this.notifier.roleUsers(2L)).thenReturn(List.of(40L, 41L));
        when(this.notifier.roleUsers(3L)).thenReturn(List.of(41L, 42L));
        final Long id = this.service.createTrigger(command("""
                {"code": "T", "name": "Told", "conditionType": "MANUAL", "stage": "CRISIS", "notifyRoleId": 2, "actions":
                 [{"description": "a", "ownerUserId": 43}, {"description": "b", "ownerRoleId": 3}]}""")).getResourceId();
        this.service.activateTrigger(id, command("{}"), true);
        this.service.fire(id, command("{\"note\": \"Now\"}"));
        verify(this.notifier).notifyUsers(eq(Set.of(40L, 41L, 42L, 43L)), eq("treasuryCfpActivation"), eq(1L), eq("cfpActivated"),
                eq(USER), eq("Contingency funding plan CRISIS: trigger T (Told) - Now"));
    }

    // ---------- what opens an activation ----------

    @Test
    void aBreachOpensOneActivationWhileItIsOpen() {
        final Long id = active("""
                {"code": "B", "name": "Breach", "conditionType": "LIMIT_BREACH", "metric": "RATIO", "level": "HARD", "stage": "ALERT"}""");
        final TreasuryLimit limit = LimitFixtures.limit(4L, LimitMetric.RATIO, LimitComparison.MIN, "20", "15", LimitUnit.PERCENT);
        assertThat(this.service.breachRaised(limit, breach(LimitLevel.WARNING), USER)).as("below the trigger's level").isEmpty();
        final TreasuryBreach hard = breach(LimitLevel.HARD);
        assertThat(this.service.breachRaised(limit, hard, USER)).containsExactly(1L);
        hard.setObservedValue(new BigDecimal("11.00"));
        assertThat(this.service.breachRaised(limit, hard, USER)).as("the same breach").isEmpty();
        TreasuryCfpActivationData activation = this.service.retrieveActivation(1L);
        assertThat(activation.occurrences()).isEqualTo(2);
        assertThat(activation.officeId()).isEqualTo(3L);
        assertThat(activation.detail()).isEqualTo("HARD breach 60 of limit L4 by Kampala: 11 against 15");

        this.service.close(1L, command("{\"comment\": \"Funded\"}"));
        assertThat(this.service.breachRaised(limit, hard, USER)).as("raised again after closing").containsExactly(2L);
        this.service.activateTrigger(id, command("{}"), false);
        hard.setId(61L);
        assertThat(this.service.breachRaised(limit, hard, USER)).as("an inactive trigger").isEmpty();
    }

    @Test
    void aBreachOfACounterpartyHasNoOffice() {
        active("{\"code\": \"B\", \"name\": \"B\", \"conditionType\": \"LIMIT_BREACH\", \"limitId\": 4, \"stage\": \"ALERT\"}");
        final TreasuryBreach breach = breach(LimitLevel.WARNING);
        breach.setScopeType(LimitScopeType.COUNTERPARTY);
        breach.setObservedValue(null);
        this.service.breachRaised(LimitFixtures.limit(4L, LimitMetric.RATIO, LimitComparison.MIN, "20", "15", LimitUnit.PERCENT), breach,
                USER);
        final TreasuryCfpActivationData activation = this.service.retrieveActivation(1L);
        assertThat(activation.officeId()).isNull();
        assertThat(activation.detail()).contains(": none against 15");
    }

    @Test
    void aStressRunOpensOneActivationPerDateScopeAndScenario() {
        active("{\"code\": \"S\", \"name\": \"S\", \"conditionType\": \"SURVIVAL_BELOW\", \"survivalDays\": 30, \"stage\": \"ALERT\"}");
        assertThat(this.service.stressRun(stress(20L, "RUN", "30", null), USER)).as("not below").isEmpty();
        assertThat(this.service.stressRun(stress(20L, "RUN", null, null), USER)).as("beyond the horizon").isEmpty();
        assertThat(this.service.stressRun(stress(20L, "RUN", "7.83", null), USER)).containsExactly(1L);
        assertThat(this.service.stressRun(stress(21L, "RUN", "6.50", null), USER)).as("a rerun").isEmpty();
        final TreasuryCfpActivationData activation = this.service.retrieveActivation(1L);
        assertThat(activation.sourceId()).as("the run that replaced the first").isEqualTo(21L);
        assertThat(activation.occurrences()).isEqualTo(2);
        assertThat(activation.detail()).isEqualTo("Scenario RUN v1 survives 6.5 days, below 30 (stress run 21)");

        assertThat(this.service.stressRun(stress(22L, "OTHER", "5", null), USER)).as("another scenario").containsExactly(2L);
        assertThat(this.service.stressRun(stress(23L, "RUN", "5", 3L), USER)).as("a branch").containsExactly(3L);
        final TreasuryRun nextDay = stress(24L, "RUN", "5", null);
        nextDay.setAsOfDate(LimitFixtures.AS_OF.plusDays(1));
        assertThat(this.service.stressRun(nextDay, USER)).as("the next day").containsExactly(4L);
    }

    // ---------- working an activation through ----------

    @Test
    void theActionsAreCompletedOneByOneThenTheActivationIsClosed() {
        final Long trigger = manual("M", "{\"description\": \"a\"}, {\"description\": \"b\"}");
        this.service.activateTrigger(trigger, command("{}"), true);
        final CommandProcessingResult fired = this.service.fire(trigger, command("{}"));
        assertThat(fired.getChanges()).containsEntry("activationId", 1L);
        this.service.updateTrigger(trigger, command("{\"actions\": []}"));
        assertThat(this.service.retrieveActivation(1L).actions()).as("copied when it opened").hasSize(2);

        assertRefused("cfp.action.not.found", () -> this.service.completeAction(1L, command("{\"actionId\": 99}")));
        final CommandProcessingResult done = this.service.completeAction(1L, command("{\"actionId\": 1, \"comment\": \"Drawn\"}"));
        assertThat(done.getChanges()).containsEntry("actionStatus", "DONE").containsEntry("openActions", 1L);
        assertRefused("cfp.action.done", () -> this.service.completeAction(1L, command("{\"actionId\": 1}")));
        final TreasuryCfpActivationData.Action action = this.service.retrieveActivation(1L).actions().getFirst();
        assertThat(action.status()).isEqualTo("DONE");
        assertThat(action.completedBy()).isEqualTo(USER);
        assertThat(action.comment()).isEqualTo("Drawn");

        this.service.close(1L, command("{\"comment\": \"Over\"}"));
        final TreasuryCfpActivationData closed = this.service.retrieveActivation(1L);
        assertThat(closed.status()).isEqualTo("CLOSED");
        assertThat(closed.closedBy()).isEqualTo(USER);
        assertThat(closed.closeComment()).isEqualTo("Over");
        assertRefused("cfp.activation.closed", () -> this.service.close(1L, command("{\"comment\": \"Again\"}")));
        assertRefused("cfp.activation.closed", () -> this.service.completeAction(1L, command("{\"actionId\": 2}")));
    }

    @Test
    void activationsByStatus() {
        final Long trigger = manual("M");
        this.service.activateTrigger(trigger, command("{}"), true);
        this.service.fire(trigger, command("{}"));
        this.service.fire(trigger, command("{}"));
        this.service.close(1L, command("{\"comment\": \"Over\"}"));
        assertThat(this.service.retrieveActivations(" open ")).extracting(TreasuryCfpActivationData::id).containsExactly(2L);
        assertThat(this.service.retrieveActivations(ActivationStatus.CLOSED.name())).hasSize(1);
        assertThat(this.service.retrieveActivations("SHUT")).as("as the other treasury lists").isEmpty();
        assertThat(this.service.retrieveActivations(null)).hasSize(2);
    }

    // ---------- summary ----------

    @Test
    void theFundingAvailableAgainstTheWorstStressedGap() {
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("UGX", "USD"));
        this.lines.add(line(1L, "A", FundingSourceType.COMMITTED_LINE_RECEIVED, "100", 5));
        this.lines.add(line(2L, "B", FundingSourceType.COMMITTED_LINE_RECEIVED, "50", 5));
        this.lines.add(line(3L, "C", FundingSourceType.SHAREHOLDER, "30", 1));
        this.lines.get(2).setIncludeInCapacity(false);
        this.lines.add(line(4L, "D", FundingSourceType.COMMITTED_LINE_RECEIVED, "9999", 1));
        this.lines.get(3).setStatus(FundingLineStatus.CLOSED);
        when(this.runs.findByRunTypeAndAsOfDateAndCurrencyCode(any(), any(), anyString())).thenReturn(new ArrayList<>());
        when(this.runs.findByRunTypeAndAsOfDateAndCurrencyCode(RunType.STRESS, LimitFixtures.AS_OF, "UGX"))
                .thenReturn(List.of(stress(21L, "RUN", "7", null), stress(20L, "RUN", "3", null), stress(22L, "MILD", null, null),
                        stress(23L, "BRANCH_ONLY", "1", 3L)));
        when(this.buckets.findByRunIdOrderByBucketSeqAscIdAsc(21L)).thenReturn(List.of(bucket("ON", "10"), bucket("D8", "-90"),
                bucket("REST", "-40")));
        when(this.buckets.findByRunIdOrderByBucketSeqAscIdAsc(22L)).thenReturn(List.of(bucket("ON", "10")));

        final TreasuryCfpSummaryData summary = this.service.summary(null);
        assertThat(summary.asOfDate()).isEqualTo(LimitFixtures.AS_OF);
        final TreasuryCfpSummaryData.Currency shillings = summary.currencies().getFirst();
        assertThat(shillings.totalAvailable()).isEqualByComparingTo("180");
        assertThat(shillings.capacityAvailable()).isEqualByComparingTo("150");
        assertThat(shillings.bySource()).extracting(TreasuryCfpSummaryData.Source::sourceType).containsExactly("COMMITTED_LINE_RECEIVED",
                "SHAREHOLDER");
        assertThat(shillings.bySource().getFirst().lines()).isEqualTo(2);
        assertThat(shillings.bySource().getFirst().amount()).isEqualByComparingTo("150");
        assertThat(shillings.scenarios()).as("the latest institution run of each").extracting(TreasuryCfpSummaryData.Scenario::runId)
                .containsExactly(22L, 21L);
        assertThat(shillings.scenarios().get(0).worstBucket()).isNull();
        assertThat(shillings.scenarios().get(0).coverageRatio()).as("no gap").isNull();
        assertThat(shillings.scenarios().get(1).worstBucket()).isEqualTo("D8");
        assertThat(shillings.worstGap()).isEqualByComparingTo("90");
        assertThat(shillings.coverageRatio()).isEqualByComparingTo("2");
        final TreasuryCfpSummaryData.Currency dollars = summary.currencies().get(1);
        assertThat(dollars.totalAvailable()).isZero();
        assertThat(dollars.coverageRatio()).isNull();
    }

    @Test
    void aLongDetailIsCutToItsColumn() {
        final Long trigger = manual("M");
        this.service.activateTrigger(trigger, command("{}"), true);
        this.service.fire(trigger, command("{\"note\": \"" + "x".repeat(1000) + "\"}"));
        assertThat(this.service.retrieveActivation(1L).detail()).hasSize(1000);
        verify(this.notifier).notifyUsers(any(), anyString(), any(), anyString(), any(), startsWith("Contingency funding plan WATCH"));
        verify(this.jdbc, org.mockito.Mockito.never()).queryForObject(contains("m_role"), any(MapSqlParameterSource.class),
                eq(Integer.class));
    }

    private Long active(final String json) {
        final Long id = this.service.createTrigger(command(json)).getResourceId();
        this.service.activateTrigger(id, command("{}"), true);
        return id;
    }

    private Long manual(final String code) {
        return manual(code, "");
    }

    private Long manual(final String code, final String actionsJson) {
        return this.service.createTrigger(command("{\"code\": \"" + code
                + "\", \"name\": \"By hand\", \"conditionType\": \"MANUAL\", \"stage\": \"WATCH\", \"actions\": [" + actionsJson + "]}"))
                .getResourceId();
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json);
    }

    private static TreasuryBreach breach(final LimitLevel level) {
        final TreasuryBreach breach = new TreasuryBreach();
        breach.setId(60L);
        breach.setLevel(level);
        breach.setScopeType(LimitScopeType.OFFICE);
        breach.setScopeId(3L);
        breach.setScopeLabel("Kampala");
        breach.setLastSeenOn(LimitFixtures.AS_OF);
        breach.setCurrencyCode("UGX");
        breach.setObservedValue(new BigDecimal("12.50"));
        breach.setHardLevel(new BigDecimal("15"));
        return breach;
    }

    private static TreasuryRun stress(final long id, final String scenario, final String days, final Long office) {
        final TreasuryRun run = LimitFixtures.run(id, RunType.STRESS, office);
        run.setScenarioCode(scenario);
        run.setScenarioVersion(1);
        run.setSurvivalDays(days == null ? null : new BigDecimal(days));
        run.setSurvivalBeyondHorizon(days == null);
        return run;
    }

    private static TreasuryRunStressBucket bucket(final String code, final String cumulative) {
        final TreasuryRunStressBucket bucket = new TreasuryRunStressBucket();
        bucket.setBucketCode(code);
        bucket.setStressedCumulative(new BigDecimal(cumulative));
        return bucket;
    }

    private static TreasuryFundingLine line(final long id, final String code, final FundingSourceType type, final String amount,
            final int days) {
        final TreasuryFundingLine line = new TreasuryFundingLine();
        line.setId(id);
        line.setCode(code);
        line.setSourceType(type);
        line.setCurrencyCode("UGX");
        line.setCommittedAmount(new BigDecimal(amount));
        line.setDrawnAmount(BigDecimal.ZERO);
        line.setDaysToAccess(days);
        line.setStatus(FundingLineStatus.ACTIVE);
        line.setIncludeInCapacity(true);
        return line;
    }
}
