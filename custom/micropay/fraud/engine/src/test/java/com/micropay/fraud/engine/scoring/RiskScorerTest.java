/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.rule.RuleHit;
import java.util.List;
import org.junit.jupiter.api.Test;

class RiskScorerTest {

    @Test
    void reasonsCombineLikeIndependentProbabilities() {
        assertThat(RiskScorer.combine(List.of())).isZero();
        assertThat(RiskScorer.combine(List.of(new RuleHit("A", 50, null)))).isEqualTo(50);
        assertThat(RiskScorer.combine(List.of(new RuleHit("A", 50, null), new RuleHit("B", 50, null)))).isEqualTo(75);
        assertThat(RiskScorer.combine(List.of(new RuleHit("A", 100, null), new RuleHit("B", 10, null)))).isEqualTo(100);
    }

    @Test
    void anomalyContributionGrowsWithTheScoreAndIsCapped() {
        assertThat(RiskScorer.anomalyContribution(0.62)).isEqualTo(25);
        assertThat(RiskScorer.anomalyContribution(0.80)).isEqualTo(60);
        assertThat(RiskScorer.anomalyContribution(0.99)).isEqualTo(60);
    }
}
