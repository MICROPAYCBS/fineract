/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * Runtime state for a maker-checker held command that is governed by a multi-stage approval workflow.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_workflow_instance")
public class WorkflowInstance extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "command_source_id", nullable = false, unique = true)
    private Long commandSourceId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_definition_id", nullable = false)
    private WorkflowDefinition workflowDefinition;

    @Column(name = "task_permission_code", nullable = false, length = 100)
    private String taskPermissionCode;

    @Column(name = "current_stage_code", nullable = false, length = 100)
    private String currentStageCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private WorkflowInstanceStatus status;

    public static WorkflowInstance create(final Long commandSourceId, final WorkflowDefinition workflowDefinition,
            final String entryStageCode) {
        final WorkflowInstance instance = new WorkflowInstance();
        instance.setCommandSourceId(commandSourceId);
        instance.setWorkflowDefinition(workflowDefinition);
        instance.setTaskPermissionCode(workflowDefinition.getTaskPermissionCode());
        instance.setCurrentStageCode(entryStageCode);
        instance.setStatus(WorkflowInstanceStatus.IN_PROGRESS);
        return instance;
    }

    public boolean isInProgress() {
        return this.status == WorkflowInstanceStatus.IN_PROGRESS;
    }
}
