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

/**
 * Determines when a stage is considered rejected: on the first rejection (ANY), only when every eligible approver has
 * rejected (ALL), or when a configured number of rejections has accumulated (THRESHOLD).
 */
public enum WorkflowRejectionPolicy {

    ANY, //
    ALL, //
    THRESHOLD;

    public static WorkflowRejectionPolicy fromString(final String value) {
        return WorkflowRejectionPolicy.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
