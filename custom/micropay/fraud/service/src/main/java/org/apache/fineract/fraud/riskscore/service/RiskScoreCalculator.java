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
package org.apache.fineract.fraud.riskscore.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.fraud.riskscore.data.RiskFactor;
import org.apache.fineract.fraud.riskscore.data.RiskInputs;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.data.RiskScoreResult;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskTier;

/**
 * Adds up the points of each factor that applies, caps the score at 100 and finds its tier. A blacklist entry in force
 * or confirmed fraud is a hard trigger: the tier is VERY_HIGH whatever the score, unless the settings turn that off.
 */
public final class RiskScoreCalculator {

    public static final String PEP_CLIENT = "PEP_CLIENT";
    public static final String PEP_OWNER = "PEP_OWNER";
    public static final String COUNTRY = "COUNTRY";
    public static final String INDUSTRY = "INDUSTRY";
    public static final String INDUSTRY_EDD = "INDUSTRY_EDD";
    public static final String ENTITY = "ENTITY";
    public static final String CUSTOMER_CLASS = "CUSTOMER_CLASS";
    public static final String CASH_INTENSIVE = "CASH_INTENSIVE";
    public static final String TURNOVER = "TURNOVER_ABOVE_EXPECTED";
    public static final String OPEN_ALERTS = "OPEN_ALERTS";
    public static final String CONFIRMED_FRAUD = "CONFIRMED_FRAUD";
    public static final String WATCHLIST = "WATCHLIST_MATCH";
    public static final String BLACKLIST = "BLACKLIST";
    public static final String NEW_CUSTOMER = "NEW_CUSTOMER";

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal DAYS_PER_MONTH = BigDecimal.valueOf(30);

    private RiskScoreCalculator() {}

    public static RiskScoreResult calculate(RiskInputs in, RiskScoreSettings s) {
        final List<RiskFactor> factors = new ArrayList<>();
        if (in.pep()) {
            add(factors, PEP_CLIENT, s.pepClient(), in.pepPosition() == null ? "The customer is a politically exposed person."
                    : "The customer is a politically exposed person (" + in.pepPosition() + ").");
        }
        if (in.pepOwners() > 0) {
            add(factors, PEP_OWNER, s.pepOwner(), in.pepOwners() == 1 ? "One beneficial owner is a politically exposed person."
                    : in.pepOwners() + " beneficial owners are politically exposed persons.");
        }
        if (in.countryLevel() == RiskLevel.HIGH) {
            add(factors, COUNTRY, s.countryHigh(), in.countryName() + " is on the high-risk country list.");
        } else if (in.countryLevel() == RiskLevel.MEDIUM) {
            add(factors, COUNTRY, s.countryMedium(), in.countryName() + " is on the medium-risk country list.");
        }
        if (in.industryLevel() == RiskLevel.HIGH) {
            add(factors, INDUSTRY, s.industryHigh(), "The industry (" + in.industryName() + ") is high risk.");
        } else if (in.industryLevel() == RiskLevel.MEDIUM) {
            add(factors, INDUSTRY, s.industryMedium(), "The industry (" + in.industryName() + ") is medium risk.");
        }
        if (in.industryEdd()) {
            add(factors, INDUSTRY_EDD, s.industryEdd(), "The industry (" + in.industryName() + ") requires enhanced due diligence.");
        }
        if (in.entity()) {
            add(factors, ENTITY, s.entity(), "The customer is an organisation.");
        }
        if (in.customerClassLevel() == RiskLevel.HIGH) {
            add(factors, CUSTOMER_CLASS, s.customerClassHigh(), "The customer class (" + in.customerClassName() + ") is high risk.");
        } else if (in.customerClassLevel() == RiskLevel.MEDIUM) {
            add(factors, CUSTOMER_CLASS, s.customerClassMedium(), "The customer class (" + in.customerClassName() + ") is medium risk.");
        }
        final BigDecimal total = in.totalCredits() == null ? BigDecimal.ZERO : in.totalCredits();
        if (total.signum() > 0 && in.cashCredits() != null) {
            final BigDecimal sharePercent = in.cashCredits().multiply(HUNDRED).divide(total, 0, RoundingMode.HALF_UP);
            if (sharePercent.compareTo(BigDecimal.valueOf(s.cashSharePercent())) >= 0) {
                add(factors, CASH_INTENSIVE, s.cashIntensive(),
                        sharePercent.toPlainString() + "% of deposits in the last " + s.lookbackDays() + " days were cash.");
            }
        }
        final BigDecimal expected = in.expectedMonthlyTurnover();
        if (expected != null && expected.signum() > 0 && total.signum() > 0) {
            final BigDecimal expectedForPeriod = expected.multiply(BigDecimal.valueOf(s.lookbackDays())).divide(DAYS_PER_MONTH, 2,
                    RoundingMode.HALF_UP);
            if (total.compareTo(expectedForPeriod) > 0) {
                add(factors, TURNOVER, s.turnoverAboveExpected(),
                        "Deposits in the last " + s.lookbackDays() + " days (" + total.stripTrailingZeros().toPlainString()
                                + ") are above the industry's expected turnover (" + expectedForPeriod.stripTrailingZeros().toPlainString()
                                + ").");
            }
        }
        if (in.openAlerts() > 0) {
            add(factors, OPEN_ALERTS, s.openAlert(),
                    in.openAlerts() == 1 ? "One fraud alert is open." : in.openAlerts() + " fraud alerts are open.");
        }
        final boolean confirmedFraud = in.confirmedAlerts() > 0;
        if (confirmedFraud) {
            add(factors, CONFIRMED_FRAUD, s.confirmedAlert(), in.confirmedAlerts() == 1 ? "One fraud alert was confirmed as fraud."
                    : in.confirmedAlerts() + " fraud alerts were confirmed as fraud.");
        }
        if (in.openWatchlistMatches() > 0) {
            add(factors, WATCHLIST, s.watchlistMatch(), in.openWatchlistMatches() == 1 ? "One watchlist match is not yet resolved."
                    : in.openWatchlistMatches() + " watchlist matches are not yet resolved.");
        }
        final boolean blacklisted = in.blacklistEntriesInForce() > 0;
        if (blacklisted) {
            add(factors, BLACKLIST, s.blacklist(), "The customer has a blacklist entry in force.");
        }
        if (s.newCustomerMonths() > 0
                && (in.activationDate() == null || in.activationDate().isAfter(in.today().minusMonths(s.newCustomerMonths())))) {
            add(factors, NEW_CUSTOMER, s.newCustomer(), in.activationDate() == null ? "The customer is not yet active."
                    : "The customer has been active for less than " + s.newCustomerMonths() + " months.");
        }

        final int score = Math.min(100, factors.stream().mapToInt(RiskFactor::points).sum());
        final boolean hardTrigger = (confirmedFraud || blacklisted) && s.veryHighOnHardTrigger();
        final RiskTier tier = hardTrigger ? RiskTier.VERY_HIGH : s.tierFor(score);
        return new RiskScoreResult(score, tier, hardTrigger, List.copyOf(factors));
    }

    private static void add(List<RiskFactor> factors, String code, int points, String detail) {
        if (points > 0) {
            factors.add(new RiskFactor(code, points, detail));
        }
    }
}
