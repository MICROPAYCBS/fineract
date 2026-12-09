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

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class WorkflowInstanceWritePlatformServiceImpl implements WorkflowInstanceWritePlatformService {

    private final WorkflowTenantConfiguration tenantConfiguration;
    private final WorkflowSelectionService workflowSelectionService;
    private final WorkflowInstanceRepository workflowInstanceRepository;
    private final WorkflowStageRouter stageRouter;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<WorkflowInstance> createInstanceForHeldCommand(final CommandSource commandSource, final JsonCommand command) {
        if (!this.tenantConfiguration.isApprovalWorkflowsEnabled()) {
            return Optional.empty();
        }

        final Long commandSourceId = commandSource.getId();
        if (commandSourceId == null) {
            log.warn("Skipping workflow instance creation because command source id is not yet assigned");
            return Optional.empty();
        }

        if (this.workflowInstanceRepository.existsByCommandSourceId(commandSourceId)) {
            return this.workflowInstanceRepository.findByCommandSourceId(commandSourceId);
        }

        final String taskPermissionCode = commandSource.getPermissionCode();
        final Optional<WorkflowDefinition> selectedDefinition = this.workflowSelectionService.selectWorkflow(taskPermissionCode);
        if (selectedDefinition.isEmpty()) {
            return Optional.empty();
        }

        final WorkflowDefinition definition = selectedDefinition.get();
        final Optional<String> entryStageCode = this.stageRouter.firstStage(definition, commandSource);
        if (entryStageCode.isEmpty()) {
            log.warn("Active workflow definition {} has no entry stage; skipping instance for command {}", definition.getId(),
                    commandSourceId);
            return Optional.empty();
        }

        final WorkflowInstance instance = WorkflowInstance.create(commandSourceId, definition, entryStageCode.get());
        return Optional.of(this.workflowInstanceRepository.saveAndFlush(instance));
    }
}
