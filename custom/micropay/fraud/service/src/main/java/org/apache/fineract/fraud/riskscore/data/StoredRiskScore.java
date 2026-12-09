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

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * A customer's row in m_client_risk_score.
 */
public record StoredRiskScore(Long clientId, int score, RiskTier computedTier, RiskTier effectiveTier, boolean hardTrigger, String factors,
        Integer settingsVersion, String trigger, OffsetDateTime calculatedOn, OffsetDateTime tierChangedOn, LocalDate firstScoredOn,
        LocalDate lastReviewedOn, Long lastReviewedBy, String reviewNote, LocalDate nextReviewDate) {
}
