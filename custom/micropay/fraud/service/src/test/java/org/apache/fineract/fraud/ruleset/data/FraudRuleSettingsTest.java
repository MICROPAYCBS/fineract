/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class FraudRuleSettingsTest {

    @Test
    void theSeededFirstVersionHoldsTheStartingValues() throws IOException {
        // the Liquibase seed and the defaults in code must not drift apart
        final Path file = Path.of("..", "starter", "src", "main", "resources", "db", "custom-changelog",
                "micropay_fraud_0008_fraud_rule_sets.xml");
        assertTrue(Files.exists(file), "run from the fraud service module: " + file.toAbsolutePath());
        final String changelog = Files.readString(file, StandardCharsets.UTF_8);
        final Matcher seed = Pattern.compile("name=\"settings\" value='([^']+)'").matcher(changelog);
        assertTrue(seed.find());
        assertEquals(JsonParser.parseString(FraudRuleSettings.DEFAULTS.toJson()), JsonParser.parseString(seed.group(1)));
    }

    @Test
    void storedSettingsFillMissingValuesButKeepTheirOwnCurrencies() {
        final FraudRuleSettings settings = FraudRuleSettings
                .fromJson("{\"alerts\":{\"threshold\":35},\"amounts\":{\"materialAmount\":{\"UGX\":500000,\"DEFAULT\":700000}}}");
        assertEquals(35, settings.integer("alerts.threshold"));
        assertEquals(60, settings.integer("alerts.mediumFrom"));
        assertEquals(0, new BigDecimal("500000").compareTo(settings.amountFor(FraudRuleSettings.MATERIAL_AMOUNT, "UGX")));
        // USD was not stored: the DEFAULT applies, not the starting USD 300
        assertEquals(0, new BigDecimal("700000").compareTo(settings.amountFor(FraudRuleSettings.MATERIAL_AMOUNT, "USD")));
        assertEquals(0, new BigDecimal("20000000").compareTo(settings.largeCashThreshold("UGX")));
    }

    @Test
    void changesMergeAndNullRemovesAnEntry() {
        final FraudRuleSettings changed = FraudRuleSettings.DEFAULTS.with(
                JsonParser.parseString("{\"rules\":{\"ODD_HOURS\":{\"enabled\":false}},\"amounts\":{\"materialAmount\":{\"KES\":null}}}")
                        .getAsJsonObject());
        assertFalse(changed.flag("rules.ODD_HOURS.enabled"));
        assertEquals(20, changed.integer("rules.ODD_HOURS.score"));
        assertNull(changed.get("amounts.materialAmount.KES"));
        assertTrue(FraudRuleSettings.DEFAULTS.flag("rules.ODD_HOURS.enabled"));
    }

    @Test
    void theApiMapShowsPlainNumbers() {
        @SuppressWarnings("unchecked")
        final Map<String, Object> amounts = (Map<String, Object>) ((Map<String, Object>) FraudRuleSettings.DEFAULTS.toMap().get("amounts"))
                .get("reportingThreshold");
        assertEquals("20000000", amounts.get("UGX").toString());
    }
}
