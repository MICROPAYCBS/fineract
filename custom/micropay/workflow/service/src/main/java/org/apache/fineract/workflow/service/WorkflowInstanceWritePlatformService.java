/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.service;

import java.util.Optional;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.workflow.domain.WorkflowInstance;

public interface WorkflowInstanceWritePlatformService {

    /**
     * Creates a workflow instance for a maker-checker held command when a matching active definition exists.
     *
     * @return the created instance, or empty when workflows are disabled or no definition matches
     */
    Optional<WorkflowInstance> createInstanceForHeldCommand(CommandSource commandSource, JsonCommand command);
}
