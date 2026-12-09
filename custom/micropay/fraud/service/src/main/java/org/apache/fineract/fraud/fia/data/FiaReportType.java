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
 * STR: suspicious transaction report about one customer. LCTR: large cash transaction report over a period (the batch
 * job is not built yet).
 */
public enum FiaReportType {

    STR, LCTR;

    public static Optional<FiaReportType> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        final String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (FiaReportType type : values()) {
            if (type.name().equals(normalized)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
