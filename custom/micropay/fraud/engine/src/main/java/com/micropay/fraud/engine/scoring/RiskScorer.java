/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package com.micropay.fraud.engine.scoring;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.event.TransactionEvent;
import com.micropay.fraud.engine.feature.BehaviourFeatures;
import com.micropay.fraud.engine.rule.FraudRule;
import com.micropay.fraud.engine.rule.RuleHit;
import com.micropay.fraud.engine.ruleset.RuleSetProvider;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Runs the rules, adds the anomaly score, and combines them into one 0 to 100 risk score. Reasons combine like
 * independent probabilities (1 - product of (1 - score/100)), so two medium reasons together score higher than either
 * alone but never above 100.
 */
@Service
@RequiredArgsConstructor
public class RiskScorer {

    public static final String ANOMALY = "ANOMALY";
    public static final String HIGH_RISK_CUSTOMER = "HIGH_RISK_CUSTOMER";

    private final List<FraudRule> rules;
    private final RuleSetProvider ruleSets;

    public RiskAssessment assess(TransactionEvent event, BehaviourFeatures features, OptionalDouble anomaly) {
        return assess(event, features, anomaly, null);
    }

    public RiskAssessment assess(TransactionEvent event, BehaviourFeatures features, OptionalDouble anomaly, String customerTier) {
        return assess(event, features, anomaly, customerTier, ruleSets.forTenant(event.tenantId()));
    }

    /**
     * @param customerTier
     *            the customer's risk tier in effect from Fineract, or null; HIGH and VERY_HIGH tighten the rules and
     *            the alert threshold (riskTiers of the fraud rules)
     * @param ruleSet
     *            the tenant's fraud rules in force: which rules are on, their points and limits, and the alert bands
     */
    public RiskAssessment assess(TransactionEvent event, BehaviourFeatures features, OptionalDouble anomaly, String customerTier,
            RuleSet ruleSet) {
        final FraudEngineProperties.RiskTiers tiers = ruleSet.riskTiers();
        final boolean tight = isHighRisk(tiers, customerTier);
        final FraudEngineProperties.Rules ruleConfig = tight
                ? ruleSet.rules().tightened(tiers.materialAmountFactor(), tiers.newClientDaysFactor())
                : ruleSet.rules();
        final List<RuleHit> hits = new ArrayList<>();
        for (FraudRule rule : rules) {
            rule.evaluate(event, features, ruleConfig).filter(hit -> ruleConfig.isEnabled(hit.code()))
                    .map(hit -> new RuleHit(hit.code(), ruleConfig.scoreFor(hit.code(), hit.score()), hit.detail())).ifPresent(hits::add);
        }
        final RuleSet.AnomalyRules anomalyRules = ruleSet.anomaly();
        final Double anomalyScore = anomaly.isPresent() ? anomaly.getAsDouble() : null;
        if (anomalyScore != null && anomalyRules.enabled() && anomalyScore >= anomalyRules.alertFrom()) {
            hits.add(new RuleHit(ANOMALY, anomalyContribution(anomalyScore, anomalyRules.alertFrom(), anomalyRules.maxScore()),
                    String.format(Locale.ROOT, "Unusual compared with this tenant's transactions (anomaly score %.2f)", anomalyScore)));
        }
        hits.sort(Comparator.comparingInt(RuleHit::score).reversed());

        final int score = combine(hits);
        final FraudEngineProperties.Alerts alerts = ruleSet.alerts();
        final Severity severity = score >= alerts.highFrom() ? Severity.HIGH
                : score >= alerts.mediumFrom() ? Severity.MEDIUM : Severity.LOW;
        final int threshold = tight ? Math.min(alerts.threshold(), tiers.alertThreshold()) : alerts.threshold();
        if (tight && !hits.isEmpty()) {
            // no points: says why a lower bar applied
            hits.add(new RuleHit(HIGH_RISK_CUSTOMER, 0,
                    "VERY_HIGH".equals(customerTier) ? "Very high-risk customer: tighter thresholds applied"
                            : "High-risk customer: tighter thresholds applied"));
        }
        return new RiskAssessment(score, severity, score >= threshold && !hits.isEmpty(), List.copyOf(hits), anomalyScore,
                ruleSet.version());
    }

    static boolean isHighRisk(FraudEngineProperties.RiskTiers tiers, String customerTier) {
        return tiers != null && tiers.enabled() && ("HIGH".equals(customerTier) || "VERY_HIGH".equals(customerTier));
    }

    /**
     * 0.62 maps to 25 and 0.80 or more to 60: the model can raise an alert on its own only when it is quite sure.
     */
    static int anomalyContribution(double anomalyScore) {
        return anomalyContribution(anomalyScore, 0.62, 60);
    }

    /** 25 points at the alert-from model score, rising to maxScore 0.18 above it. */
    static int anomalyContribution(double anomalyScore, double alertFrom, int maxScore) {
        return (int) Math.round(Math.min(maxScore, Math.max(0, 25 + (anomalyScore - alertFrom) * ((maxScore - 25) / 0.18))));
    }

    static int combine(List<RuleHit> hits) {
        double clean = 1.0;
        for (RuleHit hit : hits) {
            clean *= 1.0 - Math.min(100, Math.max(0, hit.score())) / 100.0;
        }
        return (int) Math.round((1.0 - clean) * 100);
    }
}
