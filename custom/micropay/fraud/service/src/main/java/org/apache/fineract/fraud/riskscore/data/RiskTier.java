/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
