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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class RiskScoreSettingsTest {

    @Test
    void settingsSurviveAJsonRoundTrip() {
        final RiskScoreSettings custom = new RiskScoreSettings(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21,
                22, false, 23, 24, 25);
        assertEquals(custom, RiskScoreSettings.fromJson(custom.toJson()));
        assertEquals(RiskScoreSettings.DEFAULTS, RiskScoreSettings.fromJson(RiskScoreSettings.DEFAULTS.toJson()));
    }

    @Test
    void missingKeysTakeTheStartingValues() {
        final RiskScoreSettings settings = RiskScoreSettings.fromJson("{\"pepClient\": 40}");
        assertEquals(40, settings.pepClient());
        assertEquals(RiskScoreSettings.DEFAULTS.highFrom(), settings.highFrom());
        assertEquals(RiskScoreSettings.DEFAULTS, RiskScoreSettings.fromJson(null));
    }

    @Test
    void theStartingValuesAreThoseAgreed() {
        final RiskScoreSettings s = RiskScoreSettings.DEFAULTS;
        assertEquals(25, s.pepClient());
        assertEquals(30, s.blacklist());
        assertEquals(RiskTier.LOW, s.tierFor(29));
        assertEquals(RiskTier.MEDIUM, s.tierFor(30));
        assertEquals(RiskTier.MEDIUM, s.tierFor(59));
        assertEquals(RiskTier.HIGH, s.tierFor(60));
        assertEquals(12, s.reviewMonths(RiskTier.VERY_HIGH));
        assertEquals(12, s.reviewMonths(RiskTier.HIGH));
        assertEquals(24, s.reviewMonths(RiskTier.MEDIUM));
        assertEquals(36, s.reviewMonths(RiskTier.LOW));
        // a full JSON needs no fallback
        assertEquals(s, RiskScoreSettings.fromMap(JsonParser.parseString(s.toJson()).getAsJsonObject(), java.util.Map.of()));
    }

    @Test
    void profileNamesMapToTiers() {
        assertEquals(RiskTier.VERY_HIGH, RiskTier.fromProfileName("Very High").orElseThrow());
        assertEquals(RiskTier.LOW, RiskTier.fromProfileName("Very Low").orElseThrow());
        assertEquals(RiskTier.HIGH, RiskTier.parse("high").orElseThrow());
        assertEquals(RiskTier.VERY_HIGH, RiskTier.parse("very high").orElseThrow());
    }
}
