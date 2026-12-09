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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.service.ApprovalWorkflowDecision;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowApprovalHookImplTest {

    @Mock
    private WorkflowInstanceWritePlatformService workflowInstanceWritePlatformService;

    @Mock
    private WorkflowInstanceProcessService workflowInstanceProcessService;

    @InjectMocks
    private WorkflowApprovalHookImpl hook;

    @Test
    void delegatesHeldCommandToInstanceWriteService() {
        final CommandSource commandSource = CommandSource.builder().actionName("DISBURSE").entityName("LOAN").build();
        commandSource.setId(10L);
        final JsonCommand command = JsonCommand.from("{\"principal\":500}");

        this.hook.onCommandAwaitingApproval(commandSource, command);

        verify(this.workflowInstanceWritePlatformService).createInstanceForHeldCommand(commandSource, command);
    }

    @Test
    void delegatesCheckerApproveToProcessService() {
        final CommandSource commandSource = CommandSource.builder().actionName("APPROVE").entityName("LOAN").build();
        final AppUser checker = org.mockito.Mockito.mock(AppUser.class);
        when(this.workflowInstanceProcessService.processCheckerApprove(commandSource, checker))
                .thenReturn(ApprovalWorkflowDecision.STAGE_RECORDED);

        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, this.hook.onCheckerApprove(commandSource, checker));
    }
}
