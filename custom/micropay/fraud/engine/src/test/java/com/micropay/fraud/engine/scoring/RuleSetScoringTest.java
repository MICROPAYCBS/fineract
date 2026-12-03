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

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.TestEvents;
import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.event.TransactionKind;
import com.micropay.fraud.engine.feature.BehaviourFeatures;
import com.micropay.fraud.engine.rule.FraudRule;
import com.micropay.fraud.engine.rule.FraudRules;
import com.micropay.fraud.engine.rule.RuleHit;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Scoring follows the tenant's fraud rules: rules switched off, points changed, the alert bar and the version stamped.
 */
class RuleSetScoringTest {

    private static final FraudRule ODD = (event, f, config) -> Optional.of(new RuleHit(FraudRules.ODD_HOURS, 20, "Night"));
    private static final FraudRule RAPID = (event, f, config) -> Optional.of(new RuleHit(FraudRules.RAPID_IN_OUT, 55, "Fast"));

    private final RiskScorer scorer = new RiskScorer(List.of(ODD, RAPID), null);

    @Test
    void rulesSwitchedOffAddNothingAndChangedPointsApply() {
        final RiskAssessment before = scorer.assess(event(), features(), OptionalDouble.empty(), null, rules(7, Set.of(), Map.of(), 40));
        assertThat(before.score()).isEqualTo(64); // 1 - 0.8 * 0.45
        assertThat(before.ruleSetVersion()).isEqualTo(7);

        final RiskAssessment after = scorer.assess(event(), features(), OptionalDouble.empty(), null,
                rules(8, Set.of(FraudRules.ODD_HOURS), Map.of(FraudRules.RAPID_IN_OUT, 30), 40));
        assertThat(after.reasons()).extracting(RuleHit::code).containsExactly(FraudRules.RAPID_IN_OUT);
        assertThat(after.score()).isEqualTo(30);
        assertThat(after.alert()).isFalse();
        assertThat(after.ruleSetVersion()).isEqualTo(8);

        // a lower alert threshold raises the alert
        assertThat(scorer.assess(event(), features(), OptionalDouble.empty(), null,
                rules(9, Set.of(FraudRules.ODD_HOURS), Map.of(FraudRules.RAPID_IN_OUT, 30), 30)).alert()).isTrue();
    }

    @Test
    void theAnomalyPartFollowsTheRules() {
        final RuleSet off = rules(3, Set.of(FraudRules.ODD_HOURS, FraudRules.RAPID_IN_OUT), Map.of(), 40);
        assertThat(scorer.assess(event(), features(), OptionalDouble.of(0.9), null, off).score()).isEqualTo(60);
        final RuleSet noAnomaly = new RuleSet(4, null, RuleSet.Source.FINERACT, off.rules(), off.alerts(),
                new RuleSet.AnomalyRules(false, 0.62, 60), off.autoHold(), off.watchlist(), off.riskTiers(), off.notifications());
        assertThat(scorer.assess(event(), features(), OptionalDouble.of(0.9), null, noAnomaly).score()).isZero();
        assertThat(RiskScorer.anomalyContribution(0.70, 0.70, 80)).isEqualTo(25);
        assertThat(RiskScorer.anomalyContribution(0.95, 0.70, 80)).isEqualTo(80);
    }

    private static RuleSet rules(int version, Set<String> disabled, Map<String, Integer> scores, int threshold) {
        final FraudEngineProperties.Rules rules = new FraudEngineProperties.Rules(Map.of("DEFAULT", BigDecimal.ONE),
                Map.of("DEFAULT", BigDecimal.TEN), 4.0, 10, 30, 180, 0.8, 3, 30, 0, 5, 5, 5, scores, disabled);
        return new RuleSet(version, Instant.EPOCH, RuleSet.Source.FINERACT, rules, new FraudEngineProperties.Alerts(threshold, 60, 80),
                new RuleSet.AnomalyRules(true, 0.62, 60), new FraudEngineProperties.AutoHold(false, 90),
                new RuleSet.WatchlistRules(85, new FraudEngineProperties.WatchlistHold(false, 95), Map.of()),
                new FraudEngineProperties.RiskTiers(true, 60000, 0.5, 30, 2.0), new RuleSet.NotifyRules(false, Severity.HIGH, List.of()));
    }

    private static com.micropay.fraud.engine.event.TransactionEvent event() {
        return TestEvents.savings(TransactionKind.WITHDRAWAL, 1L, 1L, 5_000_000, Instant.parse("2026-12-03T00:30:00Z"));
    }

    private static BehaviourFeatures features() {
        return new BehaviourFeatures(BigDecimal.valueOf(5_000_000), true, null, 10, 0, 0, BigDecimal.ZERO, 1L, 3, null, 0);
    }
}
