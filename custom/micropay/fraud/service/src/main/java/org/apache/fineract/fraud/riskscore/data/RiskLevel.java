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
