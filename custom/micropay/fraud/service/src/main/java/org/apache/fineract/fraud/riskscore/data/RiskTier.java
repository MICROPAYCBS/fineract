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
import java.util.Optional;

/**
 * A customer's risk tier. LOW to HIGH come from the score; VERY_HIGH only from a hard trigger (blacklisted in force or
 * confirmed fraud) or an override. {@code profileName} is the matching value of the CustomerRiskProfile code.
 */
public enum RiskTier {

    LOW("Low"), MEDIUM("Medium"), HIGH("High"), VERY_HIGH("Very High");

    private final String profileName;

    RiskTier(String profileName) {
        this.profileName = profileName;
    }

    public String profileName() {
        return profileName;
    }

    public boolean atLeast(RiskTier other) {
        return ordinal() >= other.ordinal();
    }

    public static Optional<RiskTier> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        final String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        for (RiskTier tier : values()) {
            if (tier.name().equals(normalized)) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }

    /** The tier of a CustomerRiskProfile code value name; Very Low counts as LOW. */
    public static Optional<RiskTier> fromProfileName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        if ("very low".equalsIgnoreCase(name.trim())) {
            return Optional.of(LOW);
        }
        for (RiskTier tier : values()) {
            if (tier.profileName.equalsIgnoreCase(name.trim())) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }
}
