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
import org.apache.fineract.workflow.domain.WorkflowDefinition;

/**
 * Selects the workflow which governs a held maker-checker command. At most one ACTIVE definition exists per task
 * (permission code, e.g. CREATE_LOAN); selection returns that definition when present.
 */
public interface WorkflowSelectionService {

    Optional<WorkflowDefinition> selectWorkflow(String taskPermissionCode);
}
