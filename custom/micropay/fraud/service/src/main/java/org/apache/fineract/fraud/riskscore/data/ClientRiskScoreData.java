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

import java.util.List;

/**
 * A customer's risk score as shown on their Risk tab. {@code scored} is false until the first calculation.
 */
public record ClientRiskScoreData(Long clientId, boolean scored, Integer score, String computedTier, String effectiveTier,
        boolean hardTrigger, List<RiskFactor> factors, Integer settingsVersion, String trigger, String calculatedOn, String firstScoredOn,
        String lastReviewedOn, String lastReviewedBy, String reviewNote, String nextReviewDate, boolean reviewDue,
        RiskOverrideData activeOverride, RiskOverrideData pendingOverride, List<RiskOverrideData> overrides,
        List<RiskHistoryData> history) {
}
