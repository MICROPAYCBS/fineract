/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.monetary.domain;

import java.util.Locale;

public enum LegalTenderCaptureMode {

    OFF, OPTIONAL, REQUIRED;

    public static LegalTenderCaptureMode fromString(final String value) {
        if (value == null || value.isBlank()) {
            return OPTIONAL;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "OFF" -> OFF;
            case "REQUIRED" -> REQUIRED;
            default -> OPTIONAL;
        };
    }
}
