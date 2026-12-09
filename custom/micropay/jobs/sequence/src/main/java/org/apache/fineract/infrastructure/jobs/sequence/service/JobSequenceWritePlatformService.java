/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;

public interface JobSequenceWritePlatformService {

    CommandProcessingResult create(JsonCommand command);

    CommandProcessingResult update(Long sequenceId, JsonCommand command);

    CommandProcessingResult delete(Long sequenceId);

    CommandProcessingResult execute(Long sequenceId);

    CommandProcessingResult cancelRun(Long sequenceId, Long runId);
}
