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

import java.math.BigDecimal;
import org.apache.fineract.treasury.limits.LimitLevel;
import org.apache.fineract.treasury.limits.LimitMetric;

/** Whether a breach or a stress result meets a contingency funding plan trigger. */
public final class CfpMatcher {

    private CfpMatcher() {}

    /**
     * A LIMIT_BREACH trigger names a limit, or a metric for every limit of it, and the lowest level it reacts to: a
     * WARNING trigger also meets HARD breaches.
     */
    public static boolean meetsBreach(final TriggerCondition condition, final Long triggerLimitId, final LimitMetric triggerMetric,
            final LimitLevel triggerLevel, final Long limitId, final LimitMetric metric, final LimitLevel level) {
        if (condition != TriggerCondition.LIMIT_BREACH || level == null) {
            return false;
        }
        final boolean same = triggerLimitId != null ? triggerLimitId.equals(limitId) : triggerMetric == metric;
        return same && !(triggerLevel == null ? LimitLevel.WARNING : triggerLevel).isAbove(level);
    }

    /** A SURVIVAL_BELOW trigger: a survival of fewer days, of its scenario or any; never when beyond the horizon. */
    public static boolean meetsSurvival(final TriggerCondition condition, final BigDecimal days, final String triggerScenario,
            final BigDecimal survivalDays, final boolean beyondHorizon, final String scenarioCode) {
        return condition == TriggerCondition.SURVIVAL_BELOW && !beyondHorizon && survivalDays != null && days != null
                && survivalDays.compareTo(days) < 0 && (triggerScenario == null || triggerScenario.equals(scenarioCode));
    }
}
