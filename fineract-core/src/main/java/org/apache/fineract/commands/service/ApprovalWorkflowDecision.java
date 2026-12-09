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

/**
 * Outcome of routing a checker approve/reject action through the approval workflow layer.
 */
public enum ApprovalWorkflowDecision {

    /** No workflow instance governs this command; use classic maker-checker. */
    NOT_APPLICABLE, //
    /** Stage action recorded; the command remains held and the instance advanced or unchanged. */
    STAGE_RECORDED, //
    /** All workflow stages complete; the underlying command may now execute. */
    PROCEED_TO_EXECUTE, //
    /** The workflow (and command) is rejected. */
    WORKFLOW_REJECTED;
}
