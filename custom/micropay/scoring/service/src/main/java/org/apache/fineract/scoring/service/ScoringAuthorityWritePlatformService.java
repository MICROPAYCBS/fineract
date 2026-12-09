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

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;

public interface ScoringAuthorityWritePlatformService {

    CommandProcessingResult createRule(JsonCommand command);

    CommandProcessingResult updateRule(Long ruleId, JsonCommand command);

    CommandProcessingResult deleteRule(Long ruleId, JsonCommand command);

    /**
     * Changes the outcome of a loan's latest scoring decision, with a reason from the {@code ScoringOverrideReason}
     * code.
     */
    CommandProcessingResult overrideDecision(Long decisionId, JsonCommand command);
}
