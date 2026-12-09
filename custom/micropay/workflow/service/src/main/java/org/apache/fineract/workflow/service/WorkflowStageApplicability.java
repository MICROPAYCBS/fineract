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

import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.workflow.domain.WorkflowDefinition;

/**
 * Lets another module decide that some stages of a workflow do not apply to one held command, for example a loan
 * approval that is small enough to skip the credit committee. It is consulted when the instance is created and at each
 * transition, so the answer can change while the command is in progress.
 *
 * <p>
 * With no implementation every stage applies, which is the behaviour of workflows before this interface existed. If an
 * implementation throws, the router ignores every skip for that call, so a failure never removes an approval stage.
 */
public interface WorkflowStageApplicability {

    /**
     * @return the codes of the stages of {@code definition} that the command does not need to pass; empty when all
     *         apply
     */
    Set<String> stagesToSkip(CommandSource commandSource, WorkflowDefinition definition);
}
