/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.data;

import java.util.List;

/**
 * A customer's risk score as shown on their Risk tab. {@code scored} is false until the first calculation.
 */
public record ClientRiskScoreData(Long clientId, boolean scored, Integer score, String computedTier, String effectiveTier,
        boolean hardTrigger, List<RiskFactor> factors, Integer settingsVersion, String trigger, String calculatedOn, String firstScoredOn,
        String lastReviewedOn, String lastReviewedBy, String reviewNote, String nextReviewDate, boolean reviewDue,
        RiskOverrideData activeOverride, RiskOverrideData pendingOverride, List<RiskOverrideData> overrides,
        List<RiskHistoryData> history) {
}
