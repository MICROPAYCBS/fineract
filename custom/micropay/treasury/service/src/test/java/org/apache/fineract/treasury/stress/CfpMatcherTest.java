/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.stress;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.apache.fineract.treasury.limits.LimitLevel;
import org.apache.fineract.treasury.limits.LimitMetric;
import org.junit.jupiter.api.Test;

/** Which breaches and stress results meet a trigger. */
class CfpMatcherTest {

    @Test
    void aBreachOfTheLimitOrOfAnyLimitOfTheMetricAtOrAboveTheLevel() {
        final TriggerCondition breach = TriggerCondition.LIMIT_BREACH;
        assertTrue(CfpMatcher.meetsBreach(breach, 5L, null, LimitLevel.WARNING, 5L, LimitMetric.RATIO, LimitLevel.WARNING));
        assertTrue(CfpMatcher.meetsBreach(breach, 5L, null, LimitLevel.WARNING, 5L, LimitMetric.RATIO, LimitLevel.HARD), "above the level");
        assertFalse(CfpMatcher.meetsBreach(breach, 5L, null, LimitLevel.HARD, 5L, LimitMetric.RATIO, LimitLevel.WARNING));
        assertFalse(CfpMatcher.meetsBreach(breach, 5L, null, LimitLevel.WARNING, 6L, LimitMetric.RATIO, LimitLevel.HARD), "another limit");
        assertTrue(CfpMatcher.meetsBreach(breach, null, LimitMetric.SURVIVAL_DAYS, LimitLevel.HARD, 9L, LimitMetric.SURVIVAL_DAYS,
                LimitLevel.HARD));
        assertFalse(
                CfpMatcher.meetsBreach(breach, null, LimitMetric.SURVIVAL_DAYS, LimitLevel.HARD, 9L, LimitMetric.RATIO, LimitLevel.HARD));
        assertTrue(CfpMatcher.meetsBreach(breach, 5L, null, null, 5L, LimitMetric.RATIO, LimitLevel.WARNING), "WARNING by default");
        assertFalse(CfpMatcher.meetsBreach(TriggerCondition.MANUAL, 5L, null, LimitLevel.WARNING, 5L, LimitMetric.RATIO, LimitLevel.HARD));
        assertFalse(CfpMatcher.meetsBreach(breach, 5L, null, LimitLevel.WARNING, 5L, LimitMetric.RATIO, null));
    }

    @Test
    void aSurvivalBelowTheDaysOfTheScenarioOrAny() {
        final TriggerCondition survival = TriggerCondition.SURVIVAL_BELOW;
        final BigDecimal thirty = BigDecimal.valueOf(30);
        assertTrue(CfpMatcher.meetsSurvival(survival, thirty, null, new BigDecimal("29.99"), false, "MICROPAY_RUN"));
        assertFalse(CfpMatcher.meetsSurvival(survival, thirty, null, thirty, false, "MICROPAY_RUN"), "not below");
        assertFalse(CfpMatcher.meetsSurvival(survival, thirty, null, null, true, "MICROPAY_RUN"), "beyond the horizon");
        assertTrue(CfpMatcher.meetsSurvival(survival, thirty, "COMBINED", BigDecimal.ONE, false, "COMBINED"));
        assertFalse(CfpMatcher.meetsSurvival(survival, thirty, "COMBINED", BigDecimal.ONE, false, "MARKET_WIDE"), "another scenario");
        assertFalse(CfpMatcher.meetsSurvival(TriggerCondition.LIMIT_BREACH, thirty, null, BigDecimal.ONE, false, "X"));
    }
}
