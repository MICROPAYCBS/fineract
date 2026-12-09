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

import com.micropay.fraud.engine.rule.RuleHit;
import java.util.List;

/**
 * The combined verdict on one transaction.
 *
 * @param anomalyScore
 *            the isolation forest score (0 to 1), or null when no model exists yet
 * @param ruleSetVersion
 *            the version of the fraud rules it was scored with, null for the engine's own settings
 */
public record RiskAssessment(int score, Severity severity, boolean alert, List<RuleHit> reasons, Double anomalyScore,
        Integer ruleSetVersion) {
}
