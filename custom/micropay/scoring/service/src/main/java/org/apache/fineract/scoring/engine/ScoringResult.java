/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.engine;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.scoring.domain.ScoringOutcome;

/**
 * Outcome of evaluating one scorecard against one set of inputs. Reason codes list the fired rules first, then the
 * characteristics that cost the most points against their best bin (adverse action reasons).
 */
public record ScoringResult(BigDecimal score, String grade, BigDecimal expectedPd, ScoringOutcome outcome, List<String> reasonCodes,
        List<RuleResult> ruleResults, List<PointsLine> breakdown) {

    public record RuleResult(String ruleType, String characteristic, String operator, String threshold, Object actual, boolean fired,
            ScoringOutcome outcome, String reasonCode) {
    }

    public record PointsLine(String characteristic, Object value, BigDecimal points, BigDecimal maxPoints, String reasonCode) {

        public BigDecimal shortfall() {
            return maxPoints.subtract(points);
        }
    }
}
