/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.service;

import java.util.List;
import org.apache.fineract.scoring.data.ApprovalRouteData;
import org.apache.fineract.scoring.data.ScoringAuthorityRuleData;

public interface ScoringAuthorityReadPlatformService {

    List<ScoringAuthorityRuleData> retrieveRules(String taskPermissionCode);

    ScoringAuthorityRuleData retrieveRule(Long ruleId);

    /**
     * The stages of the task's active workflow that the loan would have to pass if the command were held now.
     */
    ApprovalRouteData retrieveApprovalRoute(Long loanId, String taskPermissionCode);
}
