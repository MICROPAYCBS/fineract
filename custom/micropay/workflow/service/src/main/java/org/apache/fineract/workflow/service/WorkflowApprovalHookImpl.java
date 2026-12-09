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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.service.ApprovalWorkflowDecision;
import org.apache.fineract.commands.service.ApprovalWorkflowHook;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

@Service
@Primary
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class WorkflowApprovalHookImpl implements ApprovalWorkflowHook {

    private final WorkflowInstanceWritePlatformService workflowInstanceWritePlatformService;
    private final WorkflowInstanceProcessService workflowInstanceProcessService;

    @Override
    public void onCommandAwaitingApproval(final CommandSource commandSource, final JsonCommand command) {
        this.workflowInstanceWritePlatformService.createInstanceForHeldCommand(commandSource, command);
    }

    @Override
    public ApprovalWorkflowDecision onCheckerApprove(final CommandSource commandSource, final AppUser checker) {
        return this.workflowInstanceProcessService.processCheckerApprove(commandSource, checker);
    }

    @Override
    public ApprovalWorkflowDecision onCheckerReject(final CommandSource commandSource, final AppUser checker) {
        return this.workflowInstanceProcessService.processCheckerReject(commandSource, checker);
    }
}
