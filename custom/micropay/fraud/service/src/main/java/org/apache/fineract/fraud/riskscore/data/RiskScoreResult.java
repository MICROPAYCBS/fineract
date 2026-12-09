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
 * A calculated score (0 to 100), the tier it falls in, whether a hard trigger forced the tier, and why.
 */
public record RiskScoreResult(int score, RiskTier tier, boolean hardTrigger, List<RiskFactor> factors) {
}
