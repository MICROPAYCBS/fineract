/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.service;

import static org.apache.fineract.scoring.ScoringDatabase.command;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.scoring.ScoringDatabase;
import org.apache.fineract.scoring.authority.AuthorityContext;
import org.apache.fineract.scoring.authority.AuthorityContextBuilder;
import org.apache.fineract.scoring.data.ApprovalRouteData;
import org.apache.fineract.scoring.data.ScorecardData;
import org.apache.fineract.scoring.data.ScoringClientLimitData;
import org.apache.fineract.scoring.data.ScoringDecisionData;
import org.apache.fineract.scoring.domain.Scorecard;
import org.apache.fineract.scoring.domain.ScorecardStatus;
import org.apache.fineract.scoring.domain.ScorecardType;
import org.apache.fineract.scoring.domain.ScoringAuthorityRule;
import org.apache.fineract.scoring.domain.ScoringAuthorityRuleRepository;
import org.apache.fineract.scoring.domain.ScoringClientLimit;
import org.apache.fineract.scoring.domain.ScoringClientLimitRepository;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringDecisionRepository;
import org.apache.fineract.scoring.domain.ScoringLimitPolicy;
import org.apache.fineract.scoring.domain.ScoringLimitPolicyRepository;
import org.apache.fineract.scoring.domain.ScoringLimitStatus;
import org.apache.fineract.scoring.domain.ScoringMode;
import org.apache.fineract.scoring.domain.ScoringOutcome;
import org.apache.fineract.scoring.domain.ScoringOverride;
import org.apache.fineract.scoring.domain.ScoringOverrideRepository;
import org.apache.fineract.scoring.domain.ScoringProductConfig;
import org.apache.fineract.scoring.domain.ScoringProductConfigRepository;
import org.apache.fineract.scoring.domain.ScoringScorecardRepository;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.exception.ScorecardNotFoundException;
import org.apache.fineract.scoring.exception.ScorecardStateException;
import org.apache.fineract.scoring.exception.ScoringAuthorityRuleNotFoundException;
import org.apache.fineract.scoring.exception.ScoringDecisionNotFoundException;
import org.apache.fineract.scoring.exception.ScoringLimitPolicyNotFoundException;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.apache.fineract.scoring.limit.BehaviouralScoringService;
import org.apache.fineract.scoring.limit.ClientLimitWriter;
import org.apache.fineract.scoring.limit.LimitCheckService;
import org.apache.fineract.scoring.serialization.ScorecardDataValidator;
import org.apache.fineract.scoring.serialization.ScoringAuthorityDataValidator;
import org.apache.fineract.scoring.serialization.ScoringLimitPolicyDataValidator;
import org.apache.fineract.scoring.service.ScoringService.ScoringRun;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowStage;
import org.apache.fineract.workflow.domain.WorkflowTransition;
import org.apache.fineract.workflow.service.WorkflowSelectionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;

/** Setting scoring up, overriding, and reading the results, on the module's own SQL. */
class ScoringSetupTest {

    private static final String CARD = "{'code':'AGENT','name':'n','type':'APPLICATION','basePoints':1,"
            + "'bins':[{'characteristic':'CLIENT_AGE_YEARS','missing':true,'points':2}],"
            + "'gradeBands':[{'grade':'A','minScore':0,'maxScore':9,'outcome':'APPROVE'}],"
            + "'rules':[{'ruleType':'BLACKLISTED','outcome':'DECLINE','reasonCode':'B'},{'ruleType':'CHARACTERISTIC',"
            + "'characteristic':'CLIENT_AGE_YEARS','operator':'LT','value':'18','outcome':'DECLINE','reasonCode':'MINOR'}]}";

    private final ScoringDatabase database = new ScoringDatabase();
    private final FromJsonHelper json = new FromJsonHelper();
    private final ScoringScorecardRepository scorecards = mock(ScoringScorecardRepository.class);
    private final ScoringProductConfigRepository configs = mock(ScoringProductConfigRepository.class);
    private final ScoringDecisionRepository decisions = mock(ScoringDecisionRepository.class);
    private final ScoringOverrideRepository overrides = mock(ScoringOverrideRepository.class);
    private final ScoringAuthorityRuleRepository rules = mock(ScoringAuthorityRuleRepository.class);
    private final ScoringLimitPolicyRepository policies = mock(ScoringLimitPolicyRepository.class);
    private final ScoringClientLimitRepository limits = mock(ScoringClientLimitRepository.class);
    private final ScoringService scoring = mock(ScoringService.class);
    private final ScorecardWritePlatformService cards = new ScorecardWritePlatformServiceImpl(this.scorecards, this.configs,
            new ScorecardDataValidator(this.json), this.database.context, this.database.jdbc);
    private final ScoringReadPlatformService reads = new ScoringReadPlatformServiceImpl(this.scorecards, this.configs, this.decisions,
            this.overrides, this.scoring, this.database.jdbc, this.database.access);
    private final ScoringAuthorityWritePlatformService authority = new ScoringAuthorityWritePlatformServiceImpl(
            new ScoringAuthorityDataValidator(this.json), this.rules, this.decisions, this.overrides, this.scoring, this.database.jdbc,
            this.database.access);
    private final LimitCheckService limitCheck = new LimitCheckService(this.policies, this.limits, this.database.jdbc);
    private final ScoringLimitPlatformService limitService = new ScoringLimitPlatformServiceImpl(
            new ScoringLimitPolicyDataValidator(this.json), this.policies, this.limits, this.scorecards, this.limitCheck,
            this.database.jdbc, this.database.access);

    @BeforeEach
    void createLoans() {
        this.database.client(20, 2);
        this.database.client(23, 3);
        this.database.loan(200, 20L, 100);
        this.database.loan(230, 23L, 100);
        this.database.userOf(".2.");
    }

    @AfterEach
    void tearDown() {
        ScoringDatabase.close();
    }

    // ---- scorecards

    @Test
    void aNewScorecardIsTheNextVersionOfItsCode() {
        when(this.scorecards.findMaxVersionByCode("AGENT")).thenReturn(2);
        when(this.scorecards.saveAndFlush(any())).thenAnswer(call -> {
            final Scorecard saved = call.getArgument(0);
            saved.setId(5L);
            assertEquals(3, saved.getVersion());
            assertTrue(saved.isDraft());
            assertEquals(1, saved.getBins().size());
            assertEquals(2, saved.getRules().size());
            return saved;
        });
        assertEquals(5L, this.cards.create(command(CARD)).getResourceId());
    }

    @Test
    void onlyADraftIsReplaced() {
        final Scorecard draft = card(5L, ScorecardStatus.DRAFT);
        this.cards.update(5L, command(CARD));
        assertEquals("n", draft.getName());
        assertEquals(1, draft.getGradeBands().size());
        final InOrder order = inOrder(this.scorecards);
        order.verify(this.scorecards).flush();
        order.verify(this.scorecards).saveAndFlush(draft);
        assertEquals("error.msg.scoring.configuration.code.immutable",
                code(() -> this.cards.update(5L, command(CARD.replace("AGENT", "OTHER")))));

        card(6L, ScorecardStatus.ACTIVE);
        assertThrows(ScorecardStateException.class, () -> this.cards.update(6L, command(CARD)));
        assertThrows(ScorecardNotFoundException.class, () -> this.cards.update(7L, command(CARD)));
    }

    @Test
    void activatingRetiresThePreviousVersion() {
        final Scorecard previous = card(5L, ScorecardStatus.ACTIVE);
        final Scorecard draft = card(6L, ScorecardStatus.DRAFT);
        when(this.scorecards.findFirstByCodeAndStatus("AGENT", ScorecardStatus.ACTIVE)).thenReturn(Optional.of(previous));
        assertEquals("error.msg.scoring.configuration.grade.bands.required", code(() -> this.cards.activate(6L)));
        assertTrue(previous.isActive());

        this.cards.update(6L, command(CARD));
        this.cards.activate(6L);
        assertEquals(ScorecardStatus.RETIRED, previous.getStatus());
        assertTrue(draft.isActive());
        assertEquals(7L, draft.getActivatedBy());
        assertNotNull(draft.getActivatedOn());
        assertThrows(ScorecardStateException.class, () -> this.cards.activate(6L));
        this.cards.retire(6L);
        assertThrows(ScorecardStateException.class, () -> this.cards.retire(6L));
    }

    @Test
    void scoringOfAProduct() {
        when(this.scorecards.existsByCode("AGENT")).thenReturn(true);
        assertEquals("error.msg.scoring.configuration.loan.product.not.found",
                code(() -> this.cards.updateProductConfig(9L, command("{'scorecardCode':'AGENT','mode':'ADVISORY'}"))));
        assertEquals("error.msg.scoring.configuration.scorecard.code.unknown",
                code(() -> this.cards.updateProductConfig(5L, command("{'scorecardCode':'NOPE','mode':'ENFORCED'}"))));
        final ScoringProductConfig config = ScoringProductConfig.create(5L, "OLD", ScoringMode.ADVISORY);
        when(this.configs.findByLoanProductId(5L)).thenReturn(Optional.of(config));
        this.cards.updateProductConfig(5L, command("{'scorecardCode':'AGENT','mode':'enforced'}"));
        assertEquals(ScoringMode.ENFORCED, config.getMode());
        assertEquals("AGENT", this.reads.retrieveProductConfig(5L).scorecardCode());
        this.cards.updateProductConfig(5L, command("{'scorecardCode':'NOPE','mode':'OFF'}"));
        assertEquals("OFF", this.reads.retrieveProductConfig(5L).mode());
        assertEquals("OFF", this.reads.retrieveProductConfig(6L).mode());
        this.cards.updateProductConfig(6L, command("{'scorecardCode':'AGENT','mode':'ADVISORY'}"));
        verify(this.configs, org.mockito.Mockito.times(3)).saveAndFlush(any());
    }

    @Test
    void scorecardsAreListedByCodeAndStatus() {
        final Scorecard active = card(5L, ScorecardStatus.ACTIVE);
        final Scorecard draft = card(6L, ScorecardStatus.DRAFT);
        this.cards.update(6L, command(CARD));
        when(this.scorecards.findAllByOrderByCodeAscVersionDesc()).thenReturn(List.of(draft, active));
        assertThat(this.reads.retrieveScorecards(null, " ")).extracting(ScorecardData::id).containsExactly(6L, 5L);
        assertThat(this.reads.retrieveScorecards("AGENT", "active")).extracting(ScorecardData::id).containsExactly(5L);
        assertThat(this.reads.retrieveScorecards("OTHER", null)).isEmpty();
        final ScorecardData one = this.reads.retrieveScorecard(6L);
        assertTrue(one.bins().get(0).missing());
        assertNull(one.rules().get(0).operator());
        assertEquals("LT", one.rules().get(1).operator());
        assertThrows(ScorecardNotFoundException.class, () -> this.reads.retrieveScorecard(7L));
        assertThat(this.reads.retrieveCharacteristics()).hasSize(19);
    }

    // ---- decisions and overrides

    @Test
    void decisionsComeWithTheirOverrides() {
        final ScoringDecision decision = decision(1L, 200L, 20L);
        decision.setReasonCodes("LOW,NEW");
        decision.setRuleResults("[{\"fired\":true}]");
        final ScoringDecision later = decision(2L, 200L, 20L);
        final ScoringOverride first = override(10L, 1L, 41L);
        final ScoringOverride second = override(11L, 1L, 99L);
        when(this.decisions.findByLoanIdOrderByIdDesc(200L)).thenReturn(List.of(decision, later));
        when(this.decisions.findByClientIdOrderByIdDesc(20L)).thenReturn(List.of(decision));
        when(this.overrides.findByDecisionIdInOrderByIdAsc(any())).thenReturn(List.of(first, second));
        when(this.scoring.findEffectiveOverride(200L)).thenReturn(Optional.of(second));

        final List<ScoringDecisionData> found = this.reads.retrieveDecisions(200L, null);
        assertThat(found.get(0).reasonCodes()).containsExactly("LOW", "NEW");
        assertEquals(List.of(Map.of("fired", true)), found.get(0).ruleResults());
        assertEquals("Float verified", found.get(0).overrides().get(0).reason());
        assertFalse(found.get(0).overrides().get(0).effective());
        assertNull(found.get(0).overrides().get(1).reason());
        assertTrue(found.get(0).overrides().get(1).effective());
        assertThat(found.get(1).overrides()).isEmpty();
        assertThat(found.get(1).reasonCodes()).isEmpty();
        assertThat(this.reads.retrieveDecisions(null, 20L)).hasSize(1);
        assertThat(this.reads.retrieveDecisions(201L, null)).isEmpty();
        assertThrows(PlatformApiDataValidationException.class, () -> this.reads.retrieveDecisions(null, null));
    }

    @Test
    void decisionsOfAnotherBranchAreNotFound() {
        final ScoringDecision decision = decision(3L, 230L, 23L);
        when(this.decisions.findByLoanIdOrderByIdDesc(230L)).thenReturn(List.of(decision));
        assertThrows(ClientNotFoundException.class, () -> this.reads.retrieveDecisions(230L, null));
        assertThrows(ClientNotFoundException.class, () -> this.reads.retrieveDecisions(null, 23L));
        assertThrows(ClientNotFoundException.class, () -> this.limitService.retrieveClientLimits(23L));
    }

    @Test
    void overridingTheLatestDecisionOfAPendingLoan() {
        final ScoringDecision decision = decision(1L, 200L, 20L);
        when(this.decisions.findFirstByLoanIdOrderByIdDesc(200L)).thenReturn(Optional.of(decision));
        when(this.scoring.effectiveOutcome(decision)).thenReturn(ScoringOutcome.DECLINE);
        when(this.overrides.saveAndFlush(any())).thenAnswer(call -> {
            final ScoringOverride saved = call.getArgument(0);
            assertEquals(ScoringOutcome.DECLINE, saved.getFromOutcome());
            assertEquals(ScoringOutcome.REFER, saved.getToOutcome());
            assertEquals(20L, saved.getClientId());
            assertEquals("ok", saved.getComment());
            return saved;
        });
        assertEquals(200L, this.authority.overrideDecision(1L, command("{'toOutcome':'refer','reasonId':41,'comment':'ok'}")).getLoanId());

        assertEquals("error.msg.scoring.configuration.override.same.outcome", override(1L, "DECLINE", 41));
        assertEquals("error.msg.scoring.configuration.override.reason.unknown", override(1L, "REFER", 42));
        assertEquals("error.msg.scoring.configuration.override.reason.unknown", override(1L, "REFER", 43));
        this.database.jdbc.update("UPDATE m_loan SET loan_status_id = 200 WHERE id = 200");
        assertEquals("error.msg.scoring.configuration.override.loan.not.pending.approval", override(1L, "REFER", 41));
        verify(this.overrides).saveAndFlush(any());
    }

    @Test
    void whatCannotBeOverridden() {
        decision(1L, 200L, 20L);
        final ScoringDecision latest = decision(2L, 200L, 20L);
        when(this.decisions.findFirstByLoanIdOrderByIdDesc(200L)).thenReturn(Optional.of(latest));
        assertEquals("error.msg.scoring.configuration.override.decision.not.latest", override(1L, "REFER", 41));
        decision(3L, null, 20L);
        assertEquals("error.msg.scoring.configuration.override.no.loan", override(3L, "REFER", 41));
        decision(4L, 230L, 23L);
        assertThrows(NoAuthorizationException.class,
                () -> this.authority.overrideDecision(4L, command("{'toOutcome':'REFER','reasonId':41}")));
        assertThrows(ScoringDecisionNotFoundException.class,
                () -> this.authority.overrideDecision(9L, command("{'toOutcome':'REFER','reasonId':41}")));
        verify(this.overrides, never()).saveAndFlush(any());
    }

    // ---- authority rules

    @Test
    void authorityRulesAreCreatedReplacedAndDeleted() {
        this.authority.createRule(command("{'stageCode':'HEAD','loanProductId':5,'grades':[' d','E'],'outcomes':['refer'],'minAmount':1}"));
        final ScoringAuthorityRule rule = new ScoringAuthorityRule();
        rule.setId(3L);
        rule.setMinAmount(BigDecimal.ONE);
        when(this.rules.findById(3L)).thenReturn(Optional.of(rule));
        this.authority.updateRule(3L, command("{'stageCode':'HEAD','grades':[' d','E'],'outcomes':['refer']}"));
        assertEquals("D,E", rule.getGrades());
        assertEquals("REFER", rule.getOutcomes());
        assertNull(rule.getMinAmount(), "a condition left out is cleared");
        final ScoringAuthorityReadPlatformService readService = authorityReads(null);
        assertThat(readService.retrieveRule(3L).grades()).containsExactly("D", "E");
        this.authority.deleteRule(3L, command("{}"));
        verify(this.rules).delete(rule);

        assertEquals("error.msg.scoring.configuration.loan.product.not.found",
                code(() -> this.authority.createRule(command("{'stageCode':'HEAD','loanProductId':9}"))));
        assertThrows(ScoringAuthorityRuleNotFoundException.class, () -> this.authority.updateRule(4L, command("{'stageCode':'S'}")));
        assertThrows(ScoringAuthorityRuleNotFoundException.class, () -> this.authority.deleteRule(4L, command("{}")));
        assertThrows(ScoringAuthorityRuleNotFoundException.class, () -> readService.retrieveRule(4L));
        when(this.rules.findByTaskPermissionCodeOrderByStageCodeAscIdAsc("APPROVE_LOAN")).thenReturn(List.of(rule));
        assertThat(readService.retrieveRules("approve_loan")).hasSize(1);
        assertThat(readService.retrieveRules(" ")).isEmpty();
    }

    @Test
    void theApprovalRouteOfALoan() {
        final WorkflowDefinition workflow = WorkflowDefinition.create("APPROVE_LOAN", "Loan approval", null, 0);
        final WorkflowStage officer = stage("OFFICER");
        final WorkflowStage head = stage("HEAD");
        workflow.addStage(officer);
        workflow.addStage(head);
        workflow.addTransition(WorkflowTransition.create(officer, head, 1));
        final ScoringAuthorityReadPlatformService readService = authorityReads(workflow);
        when(this.scoring.findEffectiveOverride(200L)).thenReturn(Optional.empty());
        when(this.rules.findByTaskPermissionCodeOrderByStageCodeAscIdAsc("APPROVE_LOAN")).thenReturn(List.of(above("HEAD", "5000")));
        final ApprovalRouteData route = readService.retrieveApprovalRoute(200L, null);
        assertThat(route.amount()).isEqualByComparingTo("1000");
        assertThat(route.stages()).extracting(ApprovalRouteData.Stage::required).containsExactly(true, false);

        when(this.rules.findByTaskPermissionCodeOrderByStageCodeAscIdAsc("APPROVE_LOAN"))
                .thenReturn(List.of(above("HEAD", "5000"), above("OFFICER", "5000")));
        assertThat(readService.retrieveApprovalRoute(200L, "approve_loan").stages()).extracting(ApprovalRouteData.Stage::reason)
                .containsExactly("KEPT_AS_ENTRY_STAGE", "NO_RULE_MATCHED");

        assertThat(authorityReads(null).retrieveApprovalRoute(200L, null).stages()).isEmpty();
        assertThrows(LoanNotFoundException.class, () -> readService.retrieveApprovalRoute(230L, null));
    }

    @Test
    void amountAndExposureOfALoan() {
        this.database.loan(201, 20L, 300);
        this.database.loan(202, 20L, 200);
        this.database.loan(203, 20L, 600);
        final ScoringDecision decision = decision(1L, 200L, 20L);
        when(this.decisions.findFirstByLoanIdOrderByIdDesc(200L)).thenReturn(Optional.of(decision));
        final ScoringOverride override = override(10L, 1L, 41L);
        when(this.scoring.findEffectiveOverride(200L)).thenReturn(Optional.of(override));
        when(this.scoring.findActiveConfig(5L)).thenReturn(Optional.of(ScoringProductConfig.create(5L, "AGENT", ScoringMode.ADVISORY)));
        final AuthorityContextBuilder builder = contexts();
        final AuthorityContext context = builder.build(200L, "{\"approvedLoanAmount\":\"1500\",\"locale\":\"en\"}").orElseThrow();
        assertThat(context.amount()).as("the larger of asked and approved").isEqualByComparingTo("1500");
        assertThat(context.exposure()).as("600 outstanding and 900 approved on top").isEqualByComparingTo("3000");
        assertEquals(ScoringOutcome.REFER, context.outcome());
        assertTrue(context.overridden());
        assertTrue(context.scoringExpected());
        for (String body : new String[] { null, "[]", "{}", "{\"approvedLoanAmount\":\"abc\",\"locale\":\"en\"}",
                "{\"approvedLoanAmount\":\"10\",\"locale\":\"en\"}" }) {
            assertThat(builder.build(200L, body).orElseThrow().amount()).isEqualByComparingTo("1000");
        }
        assertTrue(builder.build(999L, null).isEmpty());
        this.database.loan(300, null, 100);
        assertThat(builder.build(300L, null).orElseThrow().exposure()).as("a group loan").isEqualByComparingTo("1000");
    }

    // ---- limits

    private static final String POLICY = "{'code':'P','name':'n','scorecardCode':'AGENT','loanProductId':5,'mode':'ENFORCED',"
            + "'bands':[{'grade':'a','maxAmount':5000}]";

    @Test
    void limitPoliciesAreCreatedAndReplaced() {
        when(this.scorecards.existsByCode("AGENT")).thenReturn(true);
        this.limitService.createPolicy(command(POLICY + ",'officeId':2,'customerClassId':1}"));
        verify(this.policies, never()).flush();
        final ScoringLimitPolicy policy = policy(4L);
        this.limitService.updatePolicy(4L, command(POLICY + "}"));
        this.limitService.updatePolicy(4L, command(POLICY + "}"));
        assertThat(policy.getBands()).hasSize(1);
        assertEquals("A", this.limitService.retrievePolicy(4L).bands().get(0).grade());
        final InOrder order = inOrder(this.policies);
        order.verify(this.policies).flush();
        order.verify(this.policies).saveAndFlush(policy);

        when(this.policies.existsByCode("P")).thenReturn(true);
        assertEquals("error.msg.scoring.configuration.limit.policy.code.exists",
                code(() -> this.limitService.createPolicy(command(POLICY + "}"))));
        assertEquals("error.msg.scoring.configuration.limit.policy.code.immutable",
                code(() -> this.limitService.updatePolicy(4L, command(POLICY.replace("'P'", "'Q'") + "}"))));
        assertEquals("error.msg.scoring.configuration.office.not.found",
                code(() -> this.limitService.updatePolicy(4L, command(POLICY + ",'officeId':99}"))));
        assertEquals("error.msg.scoring.configuration.customer.class.not.found",
                code(() -> this.limitService.updatePolicy(4L, command(POLICY + ",'customerClassId':99}"))));
        assertEquals("error.msg.scoring.configuration.loan.product.not.found",
                code(() -> this.limitService.updatePolicy(4L, command(POLICY.replace("'loanProductId':5", "'loanProductId':9") + "}"))));
        assertEquals("error.msg.scoring.configuration.scorecard.code.unknown",
                code(() -> this.limitService.updatePolicy(4L, command(POLICY.replace("AGENT", "NOPE") + "}"))));
        assertThrows(ScoringLimitPolicyNotFoundException.class, () -> this.limitService.updatePolicy(5L, command(POLICY + "}")));
        assertThrows(ScoringLimitPolicyNotFoundException.class, () -> this.limitService.retrievePolicy(5L));
        when(this.policies.findAllByOrderByCodeAsc()).thenReturn(List.of(policy));
        assertThat(this.limitService.retrievePolicies()).hasSize(1);
    }

    @Test
    void aClientsLimitsShowWhatIsLeft() {
        this.database.loan(201, 20L, 300);
        this.database.loan(202, 20L, 200);
        final ScoringLimitPolicy policy = policy(4L);
        when(this.policies.findAll()).thenReturn(List.of(policy));
        when(this.limits.findByClientIdAndStatusOrderByIdDesc(20L, ScoringLimitStatus.ACTIVE))
                .thenReturn(List.of(limit("2000", ScoringDatabase.TODAY), limit("1000", ScoringDatabase.TODAY),
                        limit("9000", ScoringDatabase.TODAY.minusDays(1))));
        final List<ScoringClientLimitData> found = this.limitService.retrieveClientLimits(20L);
        assertThat(found.get(0).used()).isEqualByComparingTo("1500");
        assertThat(found.get(0).available()).isEqualByComparingTo("500");
        assertEquals("P", found.get(0).policyCode());
        assertThat(found.get(1).available()).as("more used than allowed").isEqualByComparingTo("0");
        assertThat(found.get(2).available()).as("expired").isEqualByComparingTo("0");
        assertFalse(found.get(2).current());
        assertThat(this.limitCheck.usedOnProduct(20L, 6L, null)).isEqualByComparingTo("0");
        assertThat(this.limitCheck.usedOnProduct(20L, 5L, 201L)).isEqualByComparingTo("900");
    }

    @Test
    void theNightlyRunScoresTheClientsOfThePolicy() {
        this.database.client(21, 2);
        this.database.client(22, 2);
        this.database.jdbc.update("UPDATE m_client SET is_staff = TRUE WHERE id IN (20, 22, 23)");
        this.database.jdbc.update("UPDATE m_client SET status_enum = 600 WHERE id = 22");
        this.database.jdbc.update("UPDATE m_client SET customer_class_id = 1 WHERE id = 21");
        final ScoringLimitPolicy policy = policy(4L);
        when(this.policies.findByModeNot(ScoringMode.OFF)).thenReturn(List.of(policy));
        final ClientLimitWriter writer = mock(ClientLimitWriter.class);
        final BehaviouralScoringService run = new BehaviouralScoringService(this.policies, writer, this.database.jdbc);
        policy.setStaffOnly(true);
        assertEquals(2, run.runAll().scored());
        verify(writer).scoreClient(4L, 20L, ScoringDatabase.TODAY);
        verify(writer).scoreClient(4L, 23L, ScoringDatabase.TODAY);
        policy.setOfficeId(3L);
        assertEquals(1, run.runAll().scored());
        policy.setStaffOnly(false);
        policy.setOfficeId(null);
        policy.setCustomerClassId(1L);
        assertEquals(1, run.runAll().scored());
        verify(writer).scoreClient(4L, 21L, ScoringDatabase.TODAY);
    }

    @Test
    void aNewLimitReplacesTheOldOne() {
        final ScoringLimitPolicy policy = policy(4L);
        when(this.scorecards.existsByCode("AGENT")).thenReturn(true);
        this.limitService.updatePolicy(4L, command(POLICY + ",'validDays':10}"));
        final ScoringClientLimit old = limit("1", ScoringDatabase.TODAY);
        when(this.limits.findFirstByClientIdAndPolicyIdAndStatusOrderByIdDesc(anyLong(), anyLong(), any())).thenReturn(Optional.of(old));
        when(this.limits.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        final ScoringDecision decision = decision(1L, null, 20L);
        decision.setGrade("A");
        when(this.scoring.scoreAndRecord(LoanFacts.forClient(20L, 5L), "AGENT", ScoringMode.ENFORCED, ScoringTrigger.NIGHTLY))
                .thenReturn(new ScoringRun(decision, Map.of()));
        final ScoringClientLimit limit = new ClientLimitWriter(this.policies, this.limits, this.scoring).scoreClient(4L, 20L,
                ScoringDatabase.TODAY);
        assertEquals(ScoringLimitStatus.SUPERSEDED, old.getStatus());
        assertThat(limit.getAmount()).isEqualByComparingTo("5000");
        assertEquals(ScoringDatabase.TODAY.plusDays(9), limit.getValidTo());
        assertEquals(1L, limit.getDecisionId());
        assertEquals(policy.getLoanProductId(), limit.getLoanProductId());
    }

    // ---- rows

    private Scorecard card(final Long id, final ScorecardStatus status) {
        final Scorecard card = Scorecard.createDraft("AGENT", id.intValue(), "old", null, ScorecardType.APPLICATION, BigDecimal.ONE);
        card.setId(id);
        card.setStatus(status);
        when(this.scorecards.findById(id)).thenReturn(Optional.of(card));
        return card;
    }

    private ScoringDecision decision(final Long id, final Long loan, final Long client) {
        final ScoringDecision decision = new ScoringDecision();
        decision.setId(id);
        decision.setLoanId(loan);
        decision.setClientId(client);
        decision.setTrigger(ScoringTrigger.SUBMIT);
        decision.setMode(ScoringMode.ADVISORY);
        decision.setOutcome(ScoringOutcome.REFER);
        when(this.decisions.findById(id)).thenReturn(Optional.of(decision));
        return decision;
    }

    private static ScoringOverride override(final Long id, final Long decision, final Long reason) {
        final ScoringOverride override = new ScoringOverride();
        override.setId(id);
        override.setDecisionId(decision);
        override.setLoanId(200L);
        override.setFromOutcome(ScoringOutcome.DECLINE);
        override.setToOutcome(ScoringOutcome.REFER);
        override.setReasonCodeValueId(reason);
        return override;
    }

    private String override(final Long decision, final String outcome, final long reason) {
        return code(() -> this.authority.overrideDecision(decision, command("{'toOutcome':'" + outcome + "','reasonId':" + reason + "}")));
    }

    private ScoringLimitPolicy policy(final Long id) {
        final ScoringLimitPolicy policy = new ScoringLimitPolicy();
        policy.setId(id);
        policy.setCode("P");
        policy.setLoanProductId(5L);
        policy.setMode(ScoringMode.ADVISORY);
        when(this.policies.findById(id)).thenReturn(Optional.of(policy));
        return policy;
    }

    private static ScoringClientLimit limit(final String amount, final LocalDate to) {
        final ScoringClientLimit limit = new ScoringClientLimit();
        limit.setPolicyId(4L);
        limit.setLoanProductId(5L);
        limit.setAmount(new BigDecimal(amount));
        limit.setValidFrom(ScoringDatabase.TODAY.minusDays(5));
        limit.setValidTo(to);
        limit.setStatus(ScoringLimitStatus.ACTIVE);
        return limit;
    }

    private static ScoringAuthorityRule above(final String stage, final String amount) {
        final ScoringAuthorityRule rule = new ScoringAuthorityRule();
        rule.setStageCode(stage);
        rule.setMinAmount(new BigDecimal(amount));
        return rule;
    }

    private static WorkflowStage stage(final String code) {
        final WorkflowStage stage = new WorkflowStage();
        stage.setStageCode(code);
        stage.setName(code);
        return stage;
    }

    private AuthorityContextBuilder contexts() {
        return new AuthorityContextBuilder(this.database.jdbc, this.json, this.decisions, this.scoring);
    }

    @SuppressWarnings("unchecked")
    private ScoringAuthorityReadPlatformService authorityReads(final WorkflowDefinition workflow) {
        final ObjectProvider<WorkflowSelectionService> provider = mock(ObjectProvider.class);
        if (workflow != null) {
            final WorkflowSelectionService selection = mock(WorkflowSelectionService.class);
            when(selection.selectWorkflow(anyString())).thenReturn(Optional.of(workflow));
            when(provider.getIfAvailable()).thenReturn(selection);
        }
        return new ScoringAuthorityReadPlatformServiceImpl(this.rules, contexts(), provider, this.database.access);
    }

    private static String code(final Runnable call) {
        return assertThrows(AbstractPlatformDomainRuleException.class, call::run).getGlobalisationMessageCode();
    }
}
