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
import java.util.List;

/**
 * Which stages of the active approval workflow a loan would pass now, and why.
 *
 * @param stages
 *            in workflow order; empty when no workflow is active for the task
 */
public record ApprovalRouteData(Long loanId, String taskPermissionCode, Long workflowDefinitionId, BigDecimal amount, BigDecimal exposure,
        String grade, String outcome, boolean overridden, List<Stage> stages) {

    /**
     * @param reason
     *            NO_AUTHORITY_RULES, RULE_MATCHED, NO_RULE_MATCHED or NO_SCORING_DECISION; KEPT_AS_ENTRY_STAGE when
     *            every stage would be skipped and the entry stage is kept
     */
    public record Stage(String stageCode, String name, boolean required, String reason, List<Long> matchedRuleIds) {
    }
}
