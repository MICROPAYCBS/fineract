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

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What the score is calculated from, read from the customer's records.
 *
 * @param pepPosition
 *            the position held, when the customer is a politically exposed person
 * @param countryName
 *            the riskiest of the nationality and residence countries
 * @param cashCredits
 *            cash deposits over the look-back period
 * @param totalCredits
 *            all deposits over the look-back period
 * @param expectedMonthlyTurnover
 *            the industry's expected maximum turnover, read as a monthly figure
 * @param activationDate
 *            null while the customer is not yet active
 */
public record RiskInputs(boolean pep, String pepPosition, int pepOwners, RiskLevel countryLevel, String countryName,
        RiskLevel industryLevel, String industryName, boolean industryEdd, boolean entity, RiskLevel customerClassLevel,
        String customerClassName, BigDecimal cashCredits, BigDecimal totalCredits, BigDecimal expectedMonthlyTurnover, int openAlerts,
        int confirmedAlerts, int openWatchlistMatches, int blacklistEntriesInForce, LocalDate activationDate, LocalDate today) {
}
