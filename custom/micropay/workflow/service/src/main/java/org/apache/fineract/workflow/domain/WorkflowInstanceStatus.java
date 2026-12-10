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

import java.util.Locale;

public enum WorkflowInstanceStatus {

    IN_PROGRESS, //
    COMPLETED, //
    REJECTED, //
    RETURNED;

    public static WorkflowInstanceStatus fromString(final String value) {
        return WorkflowInstanceStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
