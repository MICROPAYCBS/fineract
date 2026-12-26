/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;

class FraudRuleSetDataValidatorTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 9, 0);

    private final FraudRuleSetDataValidator underTest = new FraudRuleSetDataValidator(new FromJsonHelper());

    @Test
    void validChangesApplyToTheBase() {
        final var values = underTest.validateSettings(
                "{\"description\":\"Lower bar\",\"settings\":{\"alerts\":{\"threshold\":35},\"rules\":{\"ODD_HOURS\":{\"enabled\":false}}}}",
                FraudRuleSettings.DEFAULTS, null);
        assertEquals(35, values.settings().integer("alerts.threshold"));
        assertEquals("Lower bar", values.description());
    }

    @Test
    void unknownWrongKindAndOutOfRangeSettingsAreRefused() {
        final List<String> params = errors("{\"settings\":{\"alerts\":{\"threshold\":0,\"mediumFrom\":\"sixty\"},"
                + "\"rules\":{\"NO_SUCH_RULE\":{\"enabled\":true},\"STRUCTURING\":{\"count\":2.5}},"
                + "\"amounts\":{\"materialAmount\":{\"ugx\":5,\"USD\":-1}},\"anomaly\":{\"enabled\":\"yes\"}}}");
        assertTrue(params.contains("settings.alerts.threshold"), params.toString());
        assertTrue(params.contains("settings.alerts.mediumFrom"));
        assertTrue(params.contains("settings.rules.NO_SUCH_RULE.enabled"));
        assertTrue(params.contains("settings.rules.STRUCTURING.count"));
        assertTrue(params.contains("settings.amounts.materialAmount.ugx"));
        assertTrue(params.contains("settings.amounts.materialAmount.USD"));
        assertTrue(params.contains("settings.anomaly.enabled"));
    }

    @Test
    void settingsMustAgreeWithEachOther() {
        assertTrue(errors("{\"settings\":{\"alerts\":{\"mediumFrom\":80,\"highFrom\":80}}}").contains("settings.alerts.highFrom"));
        assertTrue(errors("{\"settings\":{\"alerts\":{\"threshold\":65}}}").contains("settings.alerts.mediumFrom"));
        assertTrue(errors("{\"settings\":{\"autoHold\":{\"minScore\":30}}}").contains("settings.autoHold.minScore"));
        assertTrue(errors("{\"settings\":{\"rules\":{\"VELOCITY_HOUR\":{\"count\":40}}}}").contains("settings.rules.VELOCITY_HOUR.count"));
        assertTrue(errors("{\"settings\":{\"rules\":{\"ODD_HOURS\":{\"fromHour\":5}}}}").contains("settings.rules.ODD_HOURS.toHour"));
        assertTrue(errors("{\"settings\":{\"notifications\":{\"enabled\":true}}}").contains("settings.notifications.to"));
        assertTrue(errors("{\"settings\":{\"notifications\":{\"to\":[\"not-an-address\"]}}}").contains("settings.notifications.to"));
        assertTrue(errors("{\"settings\":{\"amounts\":{\"reportingThreshold\":{\"DEFAULT\":null}}}}")
                .contains("settings.amounts.reportingThreshold.DEFAULT"));
        final StringBuilder allOff = new StringBuilder("{\"settings\":{\"anomaly\":{\"enabled\":false},\"rules\":{");
        for (String rule : FraudRuleSettings.RULES) {
            allOff.append('"').append(rule).append("\":{\"enabled\":false},");
        }
        allOff.setLength(allOff.length() - 1);
        allOff.append("}}}");
        assertTrue(errors(allOff.toString()).contains("settings.rules"));
    }

    @Test
    void aSettingOfTheWrongKindIsRefusedWithItsName() {
        assertEquals(List.of("settings"), errors("{\"settings\":[1]}"));
        assertEquals(List.of("description"), errors("{\"description\":\"" + "d".repeat(301) + "\"}"));
        assertEquals(List.of("settings.notifications.to"), errors("{\"settings\":{\"notifications\":{\"to\":\"a@test.example\"}}}"));
        assertEquals(List.of("settings.notifications.to", "settings.notifications.to", "settings.notifications.to"),
                errors("{\"settings\":{\"notifications\":{\"to\":[\"a@test.example\",\"A@test.example\",\"nobody\",{}]}}}"));
        assertTrue(errors("{\"settings\":{\"amounts\":{\"materialAmount\":{\"USD\":\"ten\"}}}}")
                .contains("settings.amounts.materialAmount.USD"));
        assertTrue(errors("{\"settings\":{\"amounts\":{\"materialAmount\":{\"USD\":{\"a\":1}}}}}")
                .contains("settings.amounts.materialAmount.USD.a"));
        assertTrue(errors("{\"settings\":{\"" + FraudRuleSettings.SCHEMA_VERSION_KEY + "\":99}}")
                .contains("settings." + FraudRuleSettings.SCHEMA_VERSION_KEY));
    }

    @Test
    void aReasonIsNeededToReject() {
        assertEquals("Too low", underTest.validateReason("{\"reason\":\" Too low \"}"));
        assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateReason(null));
        assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateReason("{\"reason\":\"" + "r".repeat(501) + "\"}"));
        assertThrows(InvalidJsonException.class, () -> underTest.validateSettings(" ", FraudRuleSettings.DEFAULTS, null));
    }

    @Test
    void theEffectiveTimeIsNowOrLater() {
        assertEquals(NOW, underTest.validateApproval("{}", NOW));
        assertEquals(LocalDateTime.of(2026, 12, 3, 21, 0),
                underTest.validateApproval("{\"effectiveFrom\":\"2026-12-04T00:00:00+03:00\"}", NOW));
        // a minute behind (a slow clock) means now
        assertEquals(NOW, underTest.validateApproval("{\"effectiveFrom\":\"2026-12-03T08:59:00Z\"}", NOW));
        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.validateApproval("{\"effectiveFrom\":\"2026-12-02T00:00:00Z\"}", NOW));
        assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateApproval("{\"effectiveFrom\":\"tomorrow\"}", NOW));
        assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateReason("{}"));
    }

    private List<String> errors(String json) {
        final PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.validateSettings(json, FraudRuleSettings.DEFAULTS, null));
        return e.getErrors().stream().map(ApiParameterError::getParameterName).toList();
    }
}
