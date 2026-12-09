/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.data;

import java.util.Locale;

/**
 * The level of a country, industry or customer class as a risk factor. Industry and class levels are free text in their
 * reference tables, so anything not recognised counts as no risk.
 */
public enum RiskLevel {

    NONE, LOW, MEDIUM, HIGH;

    public static RiskLevel parse(String value) {
        if (value == null || value.isBlank()) {
            return NONE;
        }
        final String v = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        return switch (v) {
            case "HIGH", "VERY_HIGH", "H", "VH", "PROHIBITED" -> HIGH;
            case "MEDIUM", "MODERATE", "M" -> MEDIUM;
            case "LOW", "VERY_LOW", "L", "VL" -> LOW;
            default -> NONE;
        };
    }

    public static RiskLevel max(RiskLevel a, RiskLevel b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
