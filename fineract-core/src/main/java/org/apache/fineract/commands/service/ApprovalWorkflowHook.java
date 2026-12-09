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

/**
 * Extension point for multi-stage approval workflows layered on maker-checker held commands. The default no-op
 * implementation is always available; the workflow module supplies the active implementation when enabled.
 */
public interface ApprovalWorkflowHook {

    /**
     * Invoked after a command has been marked {@code AWAITING_APPROVAL} and before the transaction is rolled back.
     * Implementations should persist workflow state in a separate transaction so it survives the command rollback.
     */
    void onCommandAwaitingApproval(CommandSource commandSource, JsonCommand command);

    /**
     * Invoked when a checker approves a held command via {@code /makercheckers/{id}?command=approve}.
     */
    ApprovalWorkflowDecision onCheckerApprove(CommandSource commandSource, AppUser checker);

    /**
     * Invoked when a checker rejects a held command via {@code /makercheckers/{id}?command=reject}.
     */
    ApprovalWorkflowDecision onCheckerReject(CommandSource commandSource, AppUser checker);
}
