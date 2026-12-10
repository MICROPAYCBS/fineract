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
import java.util.Set;

public enum JobSequenceOperation {

    ADVANCE_BUSINESS_DATE;

    private static final Set<String> ALLOWED = Set.of(ADVANCE_BUSINESS_DATE.name());

    public static JobSequenceOperation fromString(final String value) {
        return JobSequenceOperation.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    public static boolean isAllowed(final String value) {
        return value != null && ALLOWED.contains(value.trim().toUpperCase(Locale.ROOT));
    }
}
