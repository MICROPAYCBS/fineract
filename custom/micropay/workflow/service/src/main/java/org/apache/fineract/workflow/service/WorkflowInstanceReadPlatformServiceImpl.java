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
import org.apache.fineract.workflow.data.WorkflowInstanceData;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
@Transactional(readOnly = true)
public class WorkflowInstanceReadPlatformServiceImpl implements WorkflowInstanceReadPlatformService {

    private final WorkflowInstanceRepository workflowInstanceRepository;

    @Override
    public Optional<WorkflowInstanceData> retrieveByCommandSourceId(final Long commandSourceId) {
        return this.workflowInstanceRepository.findByCommandSourceId(commandSourceId).map(this::map);
    }

    private WorkflowInstanceData map(final WorkflowInstance instance) {
        return WorkflowInstanceData.builder() //
                .id(instance.getId()) //
                .commandSourceId(instance.getCommandSourceId()) //
                .workflowDefinitionId(instance.getWorkflowDefinition().getId()) //
                .taskPermissionCode(instance.getTaskPermissionCode()) //
                .currentStageCode(instance.getCurrentStageCode()) //
                .status(instance.getStatus().name()) //
                .build();
    }
}
