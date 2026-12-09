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
 * One kept calculation: the score, the tier then in effect and the computed one, and why.
 */
public record RiskHistoryData(Long id, int score, String tier, String computedTier, String trigger, Integer settingsVersion,
        String overrideTier, List<RiskFactor> factors, String calculatedOn, String createdBy) {
}
