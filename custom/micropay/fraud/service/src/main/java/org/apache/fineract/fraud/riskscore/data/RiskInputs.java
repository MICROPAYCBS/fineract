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
