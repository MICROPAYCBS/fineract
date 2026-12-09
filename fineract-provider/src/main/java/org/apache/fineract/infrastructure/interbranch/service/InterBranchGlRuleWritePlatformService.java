/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.interbranch.domain.InterBranchGlRule;

public interface InterBranchGlRuleWritePlatformService {

    CommandProcessingResult createInterBranchGlRule(JsonCommand command);

    CommandProcessingResult updateInterBranchGlRule(Long ruleId, JsonCommand command);

    CommandProcessingResult deleteInterBranchGlRule(Long ruleId, JsonCommand command);

    InterBranchGlRule findWithNotFoundDetection(Long ruleId);
}
