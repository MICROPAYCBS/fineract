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

import static org.apache.fineract.workflow.api.WorkflowApiConstants.MODULE_ENABLED_PROPERTY;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowDefinitionRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class WorkflowSelectionServiceImpl implements WorkflowSelectionService {

    private final WorkflowDefinitionRepository workflowDefinitionRepository;
    private final WorkflowTenantConfiguration tenantConfiguration;

    @Override
    public Optional<WorkflowDefinition> selectWorkflow(final String taskPermissionCode) {
        // Tenant-level opt-in: when the enable-approval-workflows global configuration is disabled, no workflow
        // governs any transaction of this tenant, even if active definitions exist.
        if (!this.tenantConfiguration.isApprovalWorkflowsEnabled()) {
            return Optional.empty();
        }

        final List<WorkflowDefinition> activeDefinitions = this.workflowDefinitionRepository
                .findActiveByTaskPermissionCodeOrderByPriorityDesc(taskPermissionCode);
        return activeDefinitions.stream().findFirst();
    }
}
