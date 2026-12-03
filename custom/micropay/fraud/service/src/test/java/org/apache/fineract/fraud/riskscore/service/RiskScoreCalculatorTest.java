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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.fraud.riskscore.data.RiskFactor;
import org.apache.fineract.fraud.riskscore.data.RiskInputs;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.data.RiskScoreResult;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.junit.jupiter.api.Test;

class RiskScoreCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final LocalDate LONG_AGO = LocalDate.of(2020, 1, 1);
    private static final RiskScoreSettings S = RiskScoreSettings.DEFAULTS;

    @Test
    void anEstablishedCustomerWithNothingAgainstThemIsLow() {
        final RiskScoreResult result = RiskScoreCalculator.calculate(inputs().build(), S);
        assertEquals(0, result.score());
        assertEquals(RiskTier.LOW, result.tier());
        assertTrue(result.factors().isEmpty());
    }

    @Test
    void factorsAddUpToTheTier() {
        // PEP 25 + medium-risk country 10 = 35: MEDIUM
        RiskScoreResult result = RiskScoreCalculator.calculate(inputs().pep().country(RiskLevel.MEDIUM).build(), S);
        assertEquals(35, result.score());
        assertEquals(RiskTier.MEDIUM, result.tier());
        assertEquals(List.of("PEP_CLIENT", "COUNTRY"), codes(result));

        // + high-risk industry 15 + open alert 10 = 60: HIGH
        result = RiskScoreCalculator.calculate(inputs().pep().country(RiskLevel.MEDIUM).industry(RiskLevel.HIGH).openAlerts(2).build(), S);
        assertEquals(60, result.score());
        assertEquals(RiskTier.HIGH, result.tier());
        assertFalse(result.hardTrigger());
    }

    @Test
    void theScoreStopsAtOneHundred() {
        final RiskScoreResult result = RiskScoreCalculator.calculate(inputs().pep().pepOwners(2).country(RiskLevel.HIGH)
                .industry(RiskLevel.HIGH).edd().entity().customerClass(RiskLevel.HIGH).watchlist(1).build(), S);
        assertEquals(100, result.score());
        assertEquals(RiskTier.HIGH, result.tier());
    }

    @Test
    void aBlacklistEntryOrConfirmedFraudMakesTheTierVeryHigh() {
        RiskScoreResult result = RiskScoreCalculator.calculate(inputs().blacklisted().build(), S);
        assertEquals(30, result.score());
        assertEquals(RiskTier.VERY_HIGH, result.tier());
        assertTrue(result.hardTrigger());

        result = RiskScoreCalculator.calculate(inputs().confirmed(1).build(), S);
        assertEquals(RiskTier.VERY_HIGH, result.tier());

        final RiskScoreSettings noHardTrigger = new RiskScoreSettings(25, 20, 20, 10, 15, 7, 5, 5, 10, 0, 10, 60, 10, 90, 10, 20, 15, 30, 5,
                6, 30, 60, false, 36, 24, 12);
        result = RiskScoreCalculator.calculate(inputs().blacklisted().build(), noHardTrigger);
        assertEquals(RiskTier.MEDIUM, result.tier());
        assertFalse(result.hardTrigger());
    }

    @Test
    void cashShareAtOrAboveTheThresholdCounts() {
        RiskScoreResult result = RiskScoreCalculator.calculate(inputs().credits("600", "1000").build(), S);
        assertEquals(List.of("CASH_INTENSIVE"), codes(result));
        assertTrue(result.factors().get(0).detail().startsWith("60%"));

        result = RiskScoreCalculator.calculate(inputs().credits("590", "1000").build(), S);
        assertTrue(result.factors().isEmpty());
    }

    @Test
    void depositsAboveTheIndustrysExpectedTurnoverCount() {
        // expected 1,000 a month is 3,000 over 90 days
        RiskScoreResult result = RiskScoreCalculator.calculate(inputs().credits("0", "3001").expected("1000").build(), S);
        assertEquals(List.of("TURNOVER_ABOVE_EXPECTED"), codes(result));
        result = RiskScoreCalculator.calculate(inputs().credits("0", "3000").expected("1000").build(), S);
        assertTrue(result.factors().isEmpty());
    }

    @Test
    void newAndNotYetActiveCustomersCount() {
        assertEquals(List.of("NEW_CUSTOMER"), codes(RiskScoreCalculator.calculate(inputs().activated(TODAY.minusMonths(5)).build(), S)));
        assertEquals(List.of("NEW_CUSTOMER"), codes(RiskScoreCalculator.calculate(inputs().activated(null).build(), S)));
        assertTrue(RiskScoreCalculator.calculate(inputs().activated(TODAY.minusMonths(6)).build(), S).factors().isEmpty());
    }

    @Test
    void factorsWithNoPointsAreLeftOut() {
        // the starting settings give a medium-risk customer class no points
        assertTrue(RiskScoreCalculator.calculate(inputs().customerClass(RiskLevel.MEDIUM).build(), S).factors().isEmpty());
    }

    private static List<String> codes(RiskScoreResult result) {
        return result.factors().stream().map(RiskFactor::code).toList();
    }

    private static Builder inputs() {
        return new Builder();
    }

    private static final class Builder {

        private boolean pep;
        private int pepOwners;
        private RiskLevel country = RiskLevel.NONE;
        private RiskLevel industry = RiskLevel.NONE;
        private boolean edd;
        private boolean entity;
        private RiskLevel customerClass = RiskLevel.NONE;
        private BigDecimal cash;
        private BigDecimal total;
        private BigDecimal expected;
        private int open;
        private int confirmed;
        private int watchlist;
        private int blacklist;
        private LocalDate activation = LONG_AGO;

        Builder pep() {
            pep = true;
            return this;
        }

        Builder pepOwners(int n) {
            pepOwners = n;
            return this;
        }

        Builder country(RiskLevel level) {
            country = level;
            return this;
        }

        Builder industry(RiskLevel level) {
            industry = level;
            return this;
        }

        Builder edd() {
            edd = true;
            return this;
        }

        Builder entity() {
            entity = true;
            return this;
        }

        Builder customerClass(RiskLevel level) {
            customerClass = level;
            return this;
        }

        Builder credits(String cashCredits, String totalCredits) {
            cash = new BigDecimal(cashCredits);
            total = new BigDecimal(totalCredits);
            return this;
        }

        Builder expected(String monthly) {
            expected = new BigDecimal(monthly);
            return this;
        }

        Builder openAlerts(int n) {
            open = n;
            return this;
        }

        Builder confirmed(int n) {
            confirmed = n;
            return this;
        }

        Builder watchlist(int n) {
            watchlist = n;
            return this;
        }

        Builder blacklisted() {
            blacklist = 1;
            return this;
        }

        Builder activated(LocalDate date) {
            activation = date;
            return this;
        }

        RiskInputs build() {
            return new RiskInputs(pep, pep ? "Minister" : null, pepOwners, country, "Testland", industry, "Mining", edd, entity,
                    customerClass, "Corporate", cash, total, expected, open, confirmed, watchlist, blacklist, activation, TODAY);
        }
    }
}
