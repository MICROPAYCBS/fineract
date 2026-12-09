/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;

class RiskScoreDataValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private final RiskScoreDataValidator validator = new RiskScoreDataValidator(new FromJsonHelper());

    @Test
    void settingsChangesApplyToTheBaseVersion() {
        final RiskScoreDataValidator.SettingsValues values = validator.validateSettings(
                "{\"description\": \"Tighter\", \"settings\": {\"highFrom\": 55, \"veryHighOnHardTrigger\": false}}",
                RiskScoreSettings.DEFAULTS, null);
        assertEquals("Tighter", values.description());
        assertEquals(55, values.settings().highFrom());
        assertEquals(false, values.settings().veryHighOnHardTrigger());
        assertEquals(25, values.settings().pepClient());
    }

    @Test
    void settingsMustBeKnownWholeNumbersInRange() {
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateSettings("{\"settings\": {\"pepClent\": 5}}", RiskScoreSettings.DEFAULTS, null));
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateSettings("{\"settings\": {\"pepClient\": 101}}", RiskScoreSettings.DEFAULTS, null));
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateSettings("{\"settings\": {\"pepClient\": 2.5}}", RiskScoreSettings.DEFAULTS, null));
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateSettings("{\"settings\": {\"veryHighOnHardTrigger\": 1}}", RiskScoreSettings.DEFAULTS, null));
    }

    @Test
    void theMediumBandMustStartBelowTheHighBand() {
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateSettings("{\"settings\": {\"mediumFrom\": 60}}", RiskScoreSettings.DEFAULTS, null));
    }

    @Test
    void anOverrideNeedsAKnownTierAndAReason() {
        final RiskScoreDataValidator.OverrideValues values = validator
                .validateOverride("{\"tier\": \"very_high\", \"reason\": \"Adverse media\"}", TODAY);
        assertEquals(RiskTier.VERY_HIGH, values.tier());
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateOverride("{\"tier\": \"EXTREME\", \"reason\": \"x\"}", TODAY));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateOverride("{\"tier\": \"HIGH\"}", TODAY));
    }

    @Test
    void anOverrideExpiresInTheFuture() {
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateOverride(
                "{\"tier\": \"HIGH\", \"reason\": \"x\", \"expiryDate\": \"2026-12-03\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}",
                TODAY));
        assertEquals(LocalDate.of(2027, 1, 31), validator.validateOverride(
                "{\"tier\": \"HIGH\", \"reason\": \"x\", \"expiryDate\": \"2027-01-31\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}",
                TODAY).expiryDate());
    }

    @Test
    void countryLevelsAreNoneLowMediumOrHigh() {
        assertEquals(RiskLevel.NONE, validator.validateCountry("{\"riskLevel\": \"NONE\"}").level());
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateCountry("{\"riskLevel\": \"SEVERE\"}"));
    }

    @Test
    void signalsNeedACustomerAndCountsOfZeroOrMore() {
        assertEquals(2,
                validator.validateSignals("{\"clientId\": 7, \"openAlerts\": 2, \"confirmedAlerts\": 0, \"openWatchlistMatches\": 1}")
                        .signals().openAlerts());
        assertThrows(PlatformApiDataValidationException.class, () -> validator
                .validateSignals("{\"clientId\": 7, \"openAlerts\": -1, \"confirmedAlerts\": 0, \"openWatchlistMatches\": 0}"));
    }
}
