/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.data;

import java.util.Locale;
import java.util.Optional;

/**
 * Where a report to the FIA stands. DRAFT and REJECTED can be changed by the preparer; PENDING_APPROVAL waits for a
 * second user; APPROVED holds the final XML and can no longer change; SUBMITTED carries FIA's reference and is kept as
 * it is.
 */
public enum FiaReportStatus {

    DRAFT, PENDING_APPROVAL, APPROVED, SUBMITTED, REJECTED;

    /** The preparer may still change the report. */
    public boolean editable() {
        return this == DRAFT || this == REJECTED;
    }

    /** Not yet with the FIA: the due date still applies. */
    public boolean open() {
        return this != SUBMITTED;
    }

    public static Optional<FiaReportStatus> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        final String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        for (FiaReportStatus status : values()) {
            if (status.name().equals(normalized)) {
                return Optional.of(status);
            }
        }
        return Optional.empty();
    }
}
