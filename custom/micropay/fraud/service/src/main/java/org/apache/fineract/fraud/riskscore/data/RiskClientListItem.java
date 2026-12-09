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

/**
 * A row of the risk list: one scored customer.
 */
public record RiskClientListItem(Long clientId, String displayName, String accountNo, Long officeId, String officeName, int score,
        String computedTier, String effectiveTier, boolean overridden, boolean hardTrigger, String nextReviewDate, boolean reviewDue,
        String calculatedOn) {
}
