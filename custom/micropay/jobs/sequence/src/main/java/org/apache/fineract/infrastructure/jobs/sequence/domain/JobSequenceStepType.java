/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.domain;

import java.util.Locale;

public enum JobSequenceStepType {

    SCHEDULER_JOB, //
    OPERATION;

    public static JobSequenceStepType fromString(final String value) {
        return JobSequenceStepType.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
