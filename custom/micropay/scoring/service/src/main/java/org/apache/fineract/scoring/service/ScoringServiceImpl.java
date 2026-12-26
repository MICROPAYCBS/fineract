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

import static org.apache.fineract.scoring.api.ScoringApiConstants.MODULE_ENABLED_PROPERTY;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.scoring.domain.Scorecard;
import org.apache.fineract.scoring.domain.ScorecardBin;
import org.apache.fineract.scoring.domain.ScorecardRule;
import org.apache.fineract.scoring.domain.ScorecardStatus;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringDecisionRepository;
import org.apache.fineract.scoring.domain.ScoringMode;
import org.apache.fineract.scoring.domain.ScoringOutcome;
import org.apache.fineract.scoring.domain.ScoringOverride;
import org.apache.fineract.scoring.domain.ScoringOverrideRepository;
import org.apache.fineract.scoring.domain.ScoringProductConfig;
import org.apache.fineract.scoring.domain.ScoringProductConfigRepository;
import org.apache.fineract.scoring.domain.ScoringScorecardRepository;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.engine.ScoringEngine;
import org.apache.fineract.scoring.engine.ScoringResult;
import org.apache.fineract.scoring.exception.ScorecardNotFoundException;
import org.apache.fineract.scoring.exception.ScoringConfigurationException;
import org.apache.fineract.scoring.input.ScoringCharacteristics;
import org.apache.fineract.scoring.input.ScoringInputCollector;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ScoringServiceImpl implements ScoringService {

    private static final Gson GSON = new Gson();
    /** A later decision from one of these means new information, so an earlier override no longer applies. */
    private static final Set<ScoringTrigger> RESCORING_TRIGGERS = EnumSet.of(ScoringTrigger.SUBMIT, ScoringTrigger.MANUAL);

    private final ScoringProductConfigRepository productConfigRepository;
    private final ScoringScorecardRepository scoringScorecardRepository;
    private final ScoringDecisionRepository decisionRepository;
    private final ScoringInputCollector inputCollector;
    private final ScoringEngine scoringEngine;
    private final ScoringOverrideRepository overrideRepository;
    private final ScoringAccess access;

    @Override
    @Transactional(readOnly = true)
    public Optional<ScoringProductConfig> findActiveConfig(final Long loanProductId) {
        return this.productConfigRepository.findByLoanProductId(loanProductId).filter(config -> config.getMode() != ScoringMode.OFF);
    }

    /**
     * Runs in its own transaction on purpose. Inputs are plain reads of committed data, so they do not wait on the
     * caller's locks, and a failure here cannot mark the caller's loan transaction for rollback. The decision table has
     * no foreign key to m_loan for the same reason: the insert must not wait on the loan row the caller holds.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ScoringDecision scoreAndRecord(final LoanFacts loan, final ScoringProductConfig config, final ScoringTrigger trigger) {
        return run(loan, config.getScorecardCode(), config.getMode(), trigger).decision();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ScoringRun scoreAndRecord(final LoanFacts loan, final String scorecardCode, final ScoringMode mode,
            final ScoringTrigger trigger) {
        return run(loan, scorecardCode, mode, trigger);
    }

    private ScoringRun run(final LoanFacts loan, final String scorecardCode, final ScoringMode mode, final ScoringTrigger trigger) {
        final Scorecard scorecard = this.scoringScorecardRepository.findFirstByCodeAndStatus(scorecardCode, ScorecardStatus.ACTIVE)
                .orElseThrow(() -> new ScorecardNotFoundException(scorecardCode));
        final Map<String, Object> inputs = this.inputCollector.collect(loan, datatableCharacteristics(scorecard));
        final ScoringResult result = this.scoringEngine.evaluate(scorecard, inputs);

        final ScoringDecision decision = new ScoringDecision();
        decision.setClientId(loan.clientId());
        decision.setLoanId(loan.loanId());
        decision.setLoanProductId(loan.productId());
        decision.setTrigger(trigger);
        decision.setMode(mode);
        decision.setScorecardId(scorecard.getId());
        decision.setScorecardCode(scorecard.getCode());
        decision.setScorecardVersion(scorecard.getVersion());
        decision.setScore(result.score());
        decision.setGrade(result.grade());
        decision.setExpectedPd(result.expectedPd());
        decision.setOutcome(result.outcome());
        decision.setReasonCodes(String.join(",", result.reasonCodes()));
        decision.setRuleResults(GSON.toJson(result.ruleResults().stream().map(rule -> {
            final Map<String, Object> row = new LinkedHashMap<>();
            row.put("ruleType", rule.ruleType());
            row.put("characteristic", rule.characteristic());
            row.put("operator", rule.operator());
            row.put("threshold", rule.threshold());
            row.put("actual", jsonSafe(rule.actual()));
            row.put("fired", rule.fired());
            row.put("outcome", rule.outcome().name());
            row.put("reasonCode", rule.reasonCode());
            return row;
        }).toList()));
        decision.setPointsBreakdown(GSON.toJson(result.breakdown().stream().map(line -> {
            final Map<String, Object> row = new LinkedHashMap<>();
            row.put("characteristic", line.characteristic());
            row.put("value", jsonSafe(line.value()));
            row.put("points", line.points());
            row.put("maxPoints", line.maxPoints());
            row.put("reasonCode", line.reasonCode());
            return row;
        }).toList()));
        final Map<String, Object> snapshot = new LinkedHashMap<>();
        inputs.forEach((key, value) -> snapshot.put(key, jsonSafe(value)));
        decision.setInputsSnapshot(GSON.toJson(snapshot));
        return new ScoringRun(this.decisionRepository.saveAndFlush(decision), inputs);
    }

    @Override
    @Transactional(readOnly = true)
    public ScoringResult test(final Long scorecardId, final Long loanId) {
        final Scorecard scorecard = this.scoringScorecardRepository.findById(scorecardId)
                .orElseThrow(() -> new ScorecardNotFoundException(scorecardId));
        this.access.requireReadableLoan(loanId);
        final LoanFacts loan = this.inputCollector.loanFacts(loanId);
        if (loan == null || loan.clientId() == null) {
            throw new ScoringConfigurationException("loan.not.scorable", "Loan " + loanId + " does not exist or has no client", loanId);
        }
        return this.scoringEngine.evaluate(scorecard, this.inputCollector.collect(loan, datatableCharacteristics(scorecard)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ScoringOverride> findEffectiveOverride(final Long loanId) {
        if (loanId == null) {
            return Optional.empty();
        }
        return this.overrideRepository
                .findFirstByLoanIdOrderByIdDesc(loanId).filter(override -> !this.decisionRepository
                        .existsByLoanIdAndIdGreaterThanAndTriggerIn(loanId, override.getDecisionId(), RESCORING_TRIGGERS))
                .filter(this::stillCovers);
    }

    /**
     * An override answers what was known when it was made. The scoring at approval and disbursal can find something
     * new, such as a blacklisting: the override does not cover a worse outcome, or a decline by a rule that had not
     * fired.
     */
    private boolean stillCovers(final ScoringOverride override) {
        final ScoringDecision latest = this.decisionRepository.findFirstByLoanIdOrderByIdDesc(override.getLoanId()).orElse(null);
        if (latest == null || latest.getId().equals(override.getDecisionId())
                || latest.getOutcome().compareTo(override.getToOutcome()) <= 0) {
            return true;
        }
        final ScoringDecision overridden = this.decisionRepository.findById(override.getDecisionId()).orElse(null);
        return overridden != null && latest.getOutcome().compareTo(overridden.getOutcome()) <= 0
                && firedDeclineRules(overridden).containsAll(firedDeclineRules(latest));
    }

    private static Set<String> firedDeclineRules(final ScoringDecision decision) {
        final Set<String> fired = new HashSet<>();
        if (decision.getRuleResults() == null) {
            return fired;
        }
        for (final JsonElement element : JsonParser.parseString(decision.getRuleResults()).getAsJsonArray()) {
            final JsonObject rule = element.getAsJsonObject();
            if (rule.get("fired").getAsBoolean() && ScoringOutcome.DECLINE.name().equals(rule.get("outcome").getAsString())) {
                fired.add(rule.get("ruleType").getAsString() + ":" + rule.get("reasonCode").getAsString());
            }
        }
        return fired;
    }

    @Override
    @Transactional(readOnly = true)
    public ScoringOutcome effectiveOutcome(final ScoringDecision decision) {
        return findEffectiveOverride(decision.getLoanId()).map(ScoringOverride::getToOutcome).orElse(decision.getOutcome());
    }

    private static Set<String> datatableCharacteristics(final Scorecard scorecard) {
        final Set<String> codes = new TreeSet<>();
        scorecard.getBins().stream().map(ScorecardBin::getCharacteristic).filter(ScoringCharacteristics::isDatatable).forEach(codes::add);
        scorecard.getRules().stream().map(ScorecardRule::getCharacteristic).filter(ScoringCharacteristics::isDatatable).forEach(codes::add);
        return codes;
    }

    /**
     * Keeps numbers, booleans and text as they are and turns anything else (dates and timestamps from datatables) into
     * text, so the snapshot serialises the same on every JDK.
     */
    private static Object jsonSafe(final Object value) {
        if (value == null || value instanceof BigDecimal || value instanceof Number || value instanceof Boolean
                || value instanceof String) {
            return value;
        }
        return value.toString();
    }
}
