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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.workflow.WorkflowTestFixtures;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TerminalStageExecutionTest {

    @Mock
    private WorkflowInstanceRepository workflowInstanceRepository;

    @Test
    void completeIfArmedMarksInProgressInstanceCompleted() {
        final WorkflowInstance instance = inProgressInstance();
        when(this.workflowInstanceRepository.findById(1L)).thenReturn(Optional.of(instance));
        when(this.workflowInstanceRepository.saveAndFlush(instance)).thenReturn(instance);
        final TerminalStageExecution execution = new TerminalStageExecution(this.workflowInstanceRepository);
        execution.arm(1L);

        execution.completeIfArmed();

        assertEquals(WorkflowInstanceStatus.COMPLETED, instance.getStatus());
        verify(this.workflowInstanceRepository).saveAndFlush(instance);
    }

    @Test
    void disarmLeavesInstanceInProgressWhenExecutionFails() {
        final WorkflowInstance instance = inProgressInstance();
        final TerminalStageExecution execution = new TerminalStageExecution(this.workflowInstanceRepository);
        execution.arm(1L);

        execution.disarm();
        execution.completeIfArmed();

        assertEquals(WorkflowInstanceStatus.IN_PROGRESS, instance.getStatus());
        verify(this.workflowInstanceRepository, never()).findById(1L);
    }

    private static WorkflowInstance inProgressInstance() {
        final WorkflowDefinition definition = WorkflowTestFixtures.linearTwoStageDefinitionForApproveLoan();
        final WorkflowInstance instance = WorkflowInstance.create(42L, definition, "HEAD_OFFICE");
        instance.setId(1L);
        return instance;
    }
}
