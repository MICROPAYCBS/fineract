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

public enum JobSequenceRunStatus {

    RUNNING, //
    COMPLETED, //
    FAILED, //
    CANCELLED, //
    /** Scheduler job step skipped because the target job is missing or inactive. */
    SKIPPED;

    public static JobSequenceRunStatus fromString(final String value) {
        return JobSequenceRunStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
