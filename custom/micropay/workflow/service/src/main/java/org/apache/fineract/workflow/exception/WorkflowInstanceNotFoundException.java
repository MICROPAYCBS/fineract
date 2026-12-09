/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class WorkflowInstanceNotFoundException extends AbstractPlatformResourceNotFoundException {

    public WorkflowInstanceNotFoundException(final Long commandSourceId) {
        super("error.msg.workflow.instance.not.found", "Workflow instance for command " + commandSourceId + " does not exist",
                commandSourceId);
    }
}
