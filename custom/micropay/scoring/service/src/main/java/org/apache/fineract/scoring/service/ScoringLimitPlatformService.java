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
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.scoring.data.ScoringClientLimitData;
import org.apache.fineract.scoring.data.ScoringLimitPolicyData;

public interface ScoringLimitPlatformService {

    CommandProcessingResult createPolicy(JsonCommand command);

    CommandProcessingResult updatePolicy(Long policyId, JsonCommand command);

    List<ScoringLimitPolicyData> retrievePolicies();

    ScoringLimitPolicyData retrievePolicy(Long policyId);

    /**
     * The client's latest limit under each policy, with what is used and available today.
     */
    List<ScoringClientLimitData> retrieveClientLimits(Long clientId);
}
