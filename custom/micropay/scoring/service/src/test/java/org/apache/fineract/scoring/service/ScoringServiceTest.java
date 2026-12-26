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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.scoring.domain.RuleOperator;
import org.apache.fineract.scoring.domain.Scorecard;
import org.apache.fineract.scoring.domain.ScorecardBin;
import org.apache.fineract.scoring.domain.ScorecardGradeBand;
import org.apache.fineract.scoring.domain.ScorecardRule;
import org.apache.fineract.scoring.domain.ScorecardStatus;
import org.apache.fineract.scoring.domain.ScorecardType;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringDecisionRepository;
import org.apache.fineract.scoring.domain.ScoringMode;
import org.apache.fineract.scoring.domain.ScoringOutcome;
import org.apache.fineract.scoring.domain.ScoringOverride;
import org.apache.fineract.scoring.domain.ScoringOverrideRepository;
import org.apache.fineract.scoring.domain.ScoringProductConfig;
import org.apache.fineract.scoring.domain.ScoringProductConfigRepository;
import org.apache.fineract.scoring.domain.ScoringRuleType;
import org.apache.fineract.scoring.domain.ScoringScorecardRepository;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.engine.ExpertScorecardEngine;
import org.apache.fineract.scoring.exception.ScorecardNotFoundException;
import org.apache.fineract.scoring.exception.ScoringConfigurationException;
import org.apache.fineract.scoring.input.ScoringInputCollector;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Recording decisions, and how long an override stands. */
class ScoringServiceTest {

    private static final LoanFacts LOAN = new LoanFacts(8L, 20L, 5L, new BigDecimal("1000"), 4);

    private final ScoringProductConfigRepository configs = mock(ScoringProductConfigRepository.class);
    private final ScoringScorecardRepository scorecards = mock(ScoringScorecardRepository.class);
    private final ScoringDecisionRepository decisions = mock(ScoringDecisionRepository.class);
    private final ScoringOverrideRepository overrides = mock(ScoringOverrideRepository.class);
    private final ScoringInputCollector inputs = mock(ScoringInputCollector.class);
    private final ScoringAccess access = mock(ScoringAccess.class);
    private final ScoringService service = new ScoringServiceImpl(this.configs, this.scorecards, this.decisions, this.inputs,
            new ExpertScorecardEngine(), this.overrides, this.access);
    private final Map<String, Object> facts = new HashMap<>();
    private Scorecard scorecard;

    @BeforeEach
    void setUp() {
        this.scorecard = Scorecard.createDraft("AGENT", 3, "n", null, ScorecardType.APPLICATION, new BigDecimal("100"));
        this.scorecard.setId(11L);
        this.scorecard.addBin(ScorecardBin.create("DT:visits.last", null, null, "2026-12-01", false, new BigDecimal("50"), "VISIT"));
        this.scorecard.addGradeBand(
                ScorecardGradeBand.create("C", BigDecimal.ZERO, new BigDecimal("999"), new BigDecimal("0.1"), ScoringOutcome.REFER));
        this.scorecard.addRule(ScorecardRule.create(ScoringRuleType.BLACKLISTED, null, null, null, ScoringOutcome.DECLINE, "BLACKLISTED"));
        this.scorecard.addRule(ScorecardRule.create(ScoringRuleType.CHARACTERISTIC, "DT:visits.score", RuleOperator.LT, "5",
                ScoringOutcome.DECLINE, "POOR_VISIT"));
        when(this.scorecards.findFirstByCodeAndStatus("AGENT", ScorecardStatus.ACTIVE)).thenReturn(Optional.of(this.scorecard));
        when(this.scorecards.findById(11L)).thenReturn(Optional.of(this.scorecard));
        when(this.decisions.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        this.facts.put("DT:visits.last", LocalDate.of(2026, 12, 1));
        this.facts.put("DT:visits.score", 9);
        this.facts.put("CLIENT_BLACKLISTED_FOR_LOANS", false);
        this.facts.put("CLIENT_MONTHLY_INCOME", null);
        when(this.inputs.collect(any(), any())).thenReturn(this.facts);
    }

    @Test
    void aDecisionRecordsWhatItWasBasedOn() {
        final ScoringDecision decision = score(ScoringTrigger.SUBMIT);
        assertEquals(20L, decision.getClientId());
        assertEquals(8L, decision.getLoanId());
        assertEquals(5L, decision.getLoanProductId());
        assertEquals(ScoringMode.ENFORCED, decision.getMode());
        assertEquals(ScoringTrigger.SUBMIT, decision.getTrigger());
        assertEquals(3, decision.getScorecardVersion());
        assertThat(decision.getScore()).isEqualByComparingTo("150");
        assertEquals("C", decision.getGrade());
        assertEquals(ScoringOutcome.REFER, decision.getOutcome());
        assertThat(decision.getInputsSnapshot()).contains("\"DT:visits.last\":\"2026-12-01\"", "\"DT:visits.score\":9");
        assertThat(decision.getPointsBreakdown()).contains("\"points\":50", "\"value\":\"2026-12-01\"");
        assertThat(decision.getRuleResults()).contains("\"fired\":false", "\"threshold\":\"5\"", "\"actual\":9");
        verify(this.inputs).collect(LOAN, Set.of("DT:visits.last", "DT:visits.score"));
    }

    @Test
    void withoutAnActiveScorecardNothingIsRecorded() {
        final ScoringProductConfig config = ScoringProductConfig.create(5L, "OTHER", ScoringMode.ADVISORY);
        assertThrows(ScorecardNotFoundException.class, () -> this.service.scoreAndRecord(LOAN, config, ScoringTrigger.SUBMIT));
        verify(this.decisions, never()).saveAndFlush(any());
    }

    @Test
    void aProductSwitchedOffHasNoConfiguration() {
        when(this.configs.findByLoanProductId(5L)).thenReturn(Optional.of(ScoringProductConfig.create(5L, "AGENT", ScoringMode.OFF)));
        when(this.configs.findByLoanProductId(6L)).thenReturn(Optional.of(ScoringProductConfig.create(6L, "AGENT", ScoringMode.ADVISORY)));
        assertTrue(this.service.findActiveConfig(5L).isEmpty());
        assertTrue(this.service.findActiveConfig(6L).isPresent());
        assertTrue(this.service.findActiveConfig(7L).isEmpty());
    }

    @Test
    void aTrialRunSavesNothing() {
        when(this.inputs.loanFacts(8L)).thenReturn(LOAN);
        assertThat(this.service.test(11L, 8L).score()).isEqualByComparingTo("150");
        verify(this.decisions, never()).saveAndFlush(any());

        when(this.inputs.loanFacts(9L)).thenReturn(new LoanFacts(9L, null, 5L, null, null));
        assertThrows(ScoringConfigurationException.class, () -> this.service.test(11L, 9L), "a group loan");
        assertThrows(ScorecardNotFoundException.class, () -> this.service.test(12L, 8L));
        doThrow(new LoanNotFoundException(10L)).when(this.access).requireReadableLoan(10L);
        assertThrows(LoanNotFoundException.class, () -> this.service.test(11L, 10L));
    }

    @Test
    void anOverrideStandsWhileTheScoringFindsNothingNew() {
        this.facts.put("DT:visits.score", 1);
        final ScoringDecision declined = stored(1L, ScoringTrigger.SUBMIT);
        override(declined, ScoringOutcome.APPROVE);
        assertEquals(ScoringOutcome.APPROVE, this.service.effectiveOutcome(declined));
        final ScoringDecision atApproval = stored(2L, ScoringTrigger.APPROVE);
        assertEquals(ScoringOutcome.DECLINE, atApproval.getOutcome());
        assertEquals(ScoringOutcome.APPROVE, this.service.effectiveOutcome(atApproval), "declined for the same reason");
        this.facts.put("DT:visits.score", 9);
        assertEquals(ScoringOutcome.APPROVE, this.service.effectiveOutcome(stored(3L, ScoringTrigger.DISBURSE)), "a better result");
    }

    @Test
    void anOverrideDoesNotCoverABlacklistingThatCameLater() {
        this.facts.put("DT:visits.score", 1);
        override(stored(1L, ScoringTrigger.SUBMIT), ScoringOutcome.APPROVE);
        this.facts.put("CLIENT_BLACKLISTED_FOR_LOANS", true);
        assertEquals(ScoringOutcome.DECLINE, this.service.effectiveOutcome(stored(2L, ScoringTrigger.DISBURSE)));
    }

    @Test
    void anOverrideOfAReferralDoesNotCoverADecline() {
        override(stored(1L, ScoringTrigger.SUBMIT), ScoringOutcome.APPROVE);
        this.facts.put("DT:visits.score", 1);
        assertEquals(ScoringOutcome.DECLINE, this.service.effectiveOutcome(stored(2L, ScoringTrigger.APPROVE)));
        assertTrue(this.service.findEffectiveOverride(8L).isEmpty());
    }

    @Test
    void aDeclineByAPersonStandsWhateverTheScoringFinds() {
        override(stored(1L, ScoringTrigger.SUBMIT), ScoringOutcome.DECLINE);
        assertEquals(ScoringOutcome.DECLINE, this.service.effectiveOutcome(stored(2L, ScoringTrigger.APPROVE)));
    }

    @Test
    void scoringAgainOnRequestEndsTheOverride() {
        final ScoringDecision decision = stored(1L, ScoringTrigger.SUBMIT);
        override(decision, ScoringOutcome.APPROVE);
        when(this.decisions.existsByLoanIdAndIdGreaterThanAndTriggerIn(eq(8L), eq(1L), any(Collection.class))).thenReturn(true);
        assertEquals(ScoringOutcome.REFER, this.service.effectiveOutcome(decision));
        assertTrue(this.service.findEffectiveOverride(null).isEmpty(), "a nightly decision has no loan");
    }

    @Test
    void aDecisionWithoutRuleResultsIsComparedByOutcome() {
        final ScoringDecision old = stored(1L, ScoringTrigger.SUBMIT);
        old.setOutcome(ScoringOutcome.DECLINE);
        old.setRuleResults(null);
        override(old, ScoringOutcome.APPROVE);
        final ScoringDecision later = stored(2L, ScoringTrigger.APPROVE);
        later.setOutcome(ScoringOutcome.DECLINE);
        later.setRuleResults(null);
        assertEquals(ScoringOutcome.APPROVE, this.service.effectiveOutcome(later));
    }

    private ScoringDecision score(final ScoringTrigger trigger) {
        return this.service.scoreAndRecord(LOAN, ScoringProductConfig.create(5L, "AGENT", ScoringMode.ENFORCED), trigger);
    }

    /** Scores the loan and makes the result its latest decision. */
    private ScoringDecision stored(final Long id, final ScoringTrigger trigger) {
        final ScoringDecision decision = score(trigger);
        decision.setId(id);
        when(this.decisions.findById(id)).thenReturn(Optional.of(decision));
        when(this.decisions.findFirstByLoanIdOrderByIdDesc(8L)).thenReturn(Optional.of(decision));
        return decision;
    }

    private void override(final ScoringDecision decision, final ScoringOutcome to) {
        final ScoringOverride override = new ScoringOverride();
        override.setDecisionId(decision.getId());
        override.setLoanId(8L);
        override.setToOutcome(to);
        when(this.overrides.findFirstByLoanIdOrderByIdDesc(8L)).thenReturn(Optional.of(override));
    }
}
