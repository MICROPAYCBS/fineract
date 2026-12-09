/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;

public interface TreasuryAgentFloatWritePlatformService {

    CommandProcessingResult createAgentFloat(JsonCommand command);

    CommandProcessingResult updateAgentFloat(Long agentFloatId, JsonCommand command);

    CommandProcessingResult closeAgentFloat(Long agentFloatId, JsonCommand command);

    CommandProcessingResult createFloatRequest(Long agentFloatId, JsonCommand command);

    CommandProcessingResult approveFloatRequest(Long requestId, JsonCommand command);

    CommandProcessingResult executeFloatRequest(Long requestId, JsonCommand command);

    CommandProcessingResult cancelFloatRequest(Long requestId, JsonCommand command);

    CommandProcessingResult reverseFloatRequest(Long requestId, JsonCommand command);
}
