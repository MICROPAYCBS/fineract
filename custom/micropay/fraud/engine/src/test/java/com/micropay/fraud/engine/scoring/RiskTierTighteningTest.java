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
package com.micropay.fraud.engine.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RiskTierTighteningTest {

    private static final FraudEngineProperties.Rules RULES = new FraudEngineProperties.Rules(Map.of("UGX", BigDecimal.valueOf(1_000_000)),
            Map.of("UGX", BigDecimal.valueOf(20_000_000)), 4.0, 10, 30, 180, 0.8, 3, 30, 0, 5, 5, 5, Map.of(), Set.of());
    private static final FraudEngineProperties.RiskTiers TIERS = new FraudEngineProperties.RiskTiers(true, 60000, 0.5, 30, 2.0);

    @Test
    void highRiskCustomersGetAHalvedMaterialAmountAndADoubledNewClientWindow() {
        final FraudEngineProperties.Rules tight = RULES.tightened(TIERS.materialAmountFactor(), TIERS.newClientDaysFactor());
        assertThat(tight.materialAmountFor("UGX")).isEqualByComparingTo("500000");
        // currencies not listed fall back to half the built-in default
        assertThat(tight.materialAmountFor("EUR")).isEqualByComparingTo("500000");
        assertThat(tight.newClientDays()).isEqualTo(60);
        // the rest is unchanged
        assertThat(tight.reportingThresholdFor("UGX")).isEqualByComparingTo("20000000");
        assertThat(tight.velocityPerHour()).isEqualTo(10);
    }

    @Test
    void onlyHighAndVeryHighTiersTighten() {
        assertThat(RiskScorer.isHighRisk(TIERS, "HIGH")).isTrue();
        assertThat(RiskScorer.isHighRisk(TIERS, "VERY_HIGH")).isTrue();
        assertThat(RiskScorer.isHighRisk(TIERS, "MEDIUM")).isFalse();
        assertThat(RiskScorer.isHighRisk(TIERS, null)).isFalse();
        assertThat(RiskScorer.isHighRisk(new FraudEngineProperties.RiskTiers(false, 60000, 0.5, 30, 2.0), "HIGH")).isFalse();
    }
}
