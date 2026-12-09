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
 * Audit record of an action taken on a workflow instance at a particular stage.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_workflow_instance_action")
public class WorkflowInstanceAction extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_instance_id", nullable = false)
    private WorkflowInstance workflowInstance;

    @Column(name = "stage_code", nullable = false, length = 100)
    private String stageCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20)
    private WorkflowApprovalAction action;

    @Column(name = "comment", length = 1000)
    private String comment;

    public static WorkflowInstanceAction create(final WorkflowInstance workflowInstance, final String stageCode,
            final WorkflowApprovalAction action, final String comment) {
        final WorkflowInstanceAction instanceAction = new WorkflowInstanceAction();
        instanceAction.setWorkflowInstance(workflowInstance);
        instanceAction.setStageCode(stageCode);
        instanceAction.setAction(action);
        instanceAction.setComment(comment);
        return instanceAction;
    }
}
