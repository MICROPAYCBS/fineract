/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * A scoring decision as returned by the API. Rule results, the points breakdown and the input snapshot are returned as
 * parsed JSON, with the overrides made on this decision.
 */
public record ScoringDecisionData(Long id, Long clientId, Long loanId, Long loanProductId, String trigger, String mode, Long scorecardId,
        String scorecardCode, Integer scorecardVersion, BigDecimal score, String grade, BigDecimal expectedPd, String outcome,
        List<String> reasonCodes, Object ruleResults, Object pointsBreakdown, Object inputs, List<ScoringOverrideData> overrides,
        Long createdBy, OffsetDateTime createdOn) {
}
