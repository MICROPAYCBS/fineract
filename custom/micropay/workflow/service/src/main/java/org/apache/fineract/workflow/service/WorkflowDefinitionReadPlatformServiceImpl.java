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
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.workflow.data.WorkflowDefinitionData;
import org.apache.fineract.workflow.data.WorkflowStageData;
import org.apache.fineract.workflow.data.WorkflowTransitionData;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowDefinitionRepository;
import org.apache.fineract.workflow.domain.WorkflowDefinitionStatus;
import org.apache.fineract.workflow.domain.WorkflowStage;
import org.apache.fineract.workflow.domain.WorkflowStageAction;
import org.apache.fineract.workflow.exception.WorkflowDefinitionNotFoundException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class WorkflowDefinitionReadPlatformServiceImpl implements WorkflowDefinitionReadPlatformService {

    private final WorkflowDefinitionRepository workflowDefinitionRepository;

    @Override
    public List<WorkflowDefinitionData> retrieveAll(final String taskPermissionCode, final String status) {
        final List<WorkflowDefinition> definitions;
        if (StringUtils.isNotBlank(taskPermissionCode) && StringUtils.isNotBlank(status)) {
            definitions = this.workflowDefinitionRepository.findByTaskPermissionCodeAndStatus(taskPermissionCode, statusFrom(status));
        } else if (StringUtils.isNotBlank(taskPermissionCode)) {
            definitions = this.workflowDefinitionRepository.findByTaskPermissionCode(taskPermissionCode);
        } else if (StringUtils.isNotBlank(status)) {
            definitions = this.workflowDefinitionRepository.findByStatus(statusFrom(status));
        } else {
            definitions = this.workflowDefinitionRepository.findAll();
        }
        return definitions.stream().map(this::mapToData).toList();
    }

    @Override
    public WorkflowDefinitionData retrieveOne(final Long definitionId) {
        final WorkflowDefinition definition = this.workflowDefinitionRepository.findById(definitionId)
                .orElseThrow(() -> new WorkflowDefinitionNotFoundException(definitionId));
        return mapToData(definition);
    }

    private static WorkflowDefinitionStatus statusFrom(final String status) {
        final WorkflowDefinitionStatus found = EnumUtils.getEnumIgnoreCase(WorkflowDefinitionStatus.class, status.trim());
        if (found == null) {
            throw new UnrecognizedQueryParamException("status", status, (Object[]) WorkflowDefinitionStatus.values());
        }
        return found;
    }

    private WorkflowDefinitionData mapToData(final WorkflowDefinition definition) {
        final List<WorkflowStageData> stages = definition.getStages().stream().map(this::mapToStageData).toList();
        final List<WorkflowTransitionData> transitions = definition.getTransitions().stream()
                .map(transition -> WorkflowTransitionData.builder() //
                        .id(transition.getId()) //
                        .fromStageCode(transition.getFromStage().getStageCode()) //
                        .toStageCode(transition.getToStage().getStageCode()) //
                        .sequenceNo(transition.getSequenceNo()) //
                        .build())
                .toList();

        return WorkflowDefinitionData.builder() //
                .id(definition.getId()) //
                .taskPermissionCode(definition.getTaskPermissionCode()) //
                .name(definition.getName()) //
                .description(definition.getDescription()) //
                .status(definition.getStatus().name()) //
                .priority(definition.getPriority()) //
                .stages(stages) //
                .transitions(transitions) //
                .build();
    }

    private WorkflowStageData mapToStageData(final WorkflowStage stage) {
        final List<String> actions = stage.getActions().stream().map(WorkflowStageAction::getAction).map(Enum::name).toList();

        return WorkflowStageData.builder() //
                .id(stage.getId()) //
                .stageCode(stage.getStageCode()) //
                .name(stage.getName()) //
                .stageType(stage.getStageType().name()) //
                .requiredApprovals(stage.getRequiredApprovals()) //
                .rejectionPolicy(stage.getRejectionPolicy().name()) //
                .rejectionThreshold(stage.getRejectionThreshold()) //
                .expiryPeriodUnit(stage.getExpiryPeriodUnit() != null ? stage.getExpiryPeriodUnit().name() : null) //
                .expiryPeriodValue(stage.getExpiryPeriodValue()) //
                .escalationEnabled(stage.isEscalationEnabled()) //
                .escalationTargetStageCode(stage.getEscalationTargetStageCode()) //
                .allowCrossBranchAccess(stage.isAllowCrossBranchAccess()) //
                .requireDistinctApprover(stage.isRequireDistinctApprover()) //
                .roleId(stage.getRole() != null ? stage.getRole().getId() : null) //
                .roleName(stage.getRole() != null ? stage.getRole().getName() : null) //
                .actions(actions) //
                .build();
    }
}
