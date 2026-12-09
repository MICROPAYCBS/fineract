/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.commands.service;

import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;

@Service
public class NoOpApprovalWorkflowHook implements ApprovalWorkflowHook {

    @Override
    public void onCommandAwaitingApproval(final CommandSource commandSource, final JsonCommand command) {
        // no-op when the workflow module is disabled or not on the classpath
    }

    @Override
    public ApprovalWorkflowDecision onCheckerApprove(final CommandSource commandSource, final AppUser checker) {
        return ApprovalWorkflowDecision.NOT_APPLICABLE;
    }

    @Override
    public ApprovalWorkflowDecision onCheckerReject(final CommandSource commandSource, final AppUser checker) {
        return ApprovalWorkflowDecision.NOT_APPLICABLE;
    }
}
