/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.ruleset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.scoring.Severity;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/** Every setting is checked before a version is used, and the message names the setting that is wrong. */
class RuleSetSettingsTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private Map<String, Object> settings;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws IOException {
        settings = json.readValue(RuleSetProviderTest.seededSettings(), Map.class);
    }

    /** Puts a JSON value at the path, or takes the setting out when there is no value. */
    @SuppressWarnings("unchecked")
    private void set(String path, String value) {
        final List<String> parts = Arrays.asList(path.split("\\."));
        Map<String, Object> parent = settings;
        for (String part : parts.subList(0, parts.size() - 1)) {
            parent = (Map<String, Object>) parent.get(part);
        }
        if (value == null) {
            assertThat(parent).containsKey(parts.getLast());
            parent.remove(parts.getLast());
        } else {
            parent.put(parts.getLast(), json.readValue(value, Object.class));
        }
    }

    private RuleSet read() {
        return RuleSet.fromSettings(settings, 1, null, RuleSet.Source.FINERACT, RuleSetProviderTest.properties());
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '\'', value = { "alerts.threshold, , alerts.threshold is missing",
            "alerts.threshold, '\"40\"', alerts.threshold must be a number", "alerts.threshold, 0, whole number from 1 to 100",
            "alerts.threshold, 101, whole number from 1 to 100", "alerts.threshold, 40.5, whole number from 1 to 100",
            "alerts.mediumFrom, 80, alerts.mediumFrom must be below alerts.highFrom",
            "rules.RAPID_IN_OUT.share, 0, rules.RAPID_IN_OUT.share must be from 0.01 to 1.0",
            "rules.RAPID_IN_OUT.share, 1.1, rules.RAPID_IN_OUT.share must be from 0.01 to 1.0",
            "autoHold.enabled, '\"yes\"', autoHold.enabled must be true or false", "autoHold, 5, autoHold.enabled must be true or false",
            "notifications.minSeverity, '\"URGENT\"', 'notifications.minSeverity must be LOW, MEDIUM or HIGH'",
            "notifications.minSeverity, , 'notifications.minSeverity must be LOW, MEDIUM or HIGH'",
            "amounts.materialAmount, , amounts.materialAmount must list amounts by currency",
            "amounts.materialAmount, '{\"UGX\":5}', amounts.materialAmount must list amounts by currency",
            "amounts.reportingThreshold, '{\"DEFAULT\":0}', amounts.reportingThreshold.DEFAULT must be an amount above 0",
            "amounts.reportingThreshold, '{\"DEFAULT\":5,\"USD\":\"x\"}', amounts.reportingThreshold.USD must be an amount above 0" })
    void aSettingThatCannotBeUsedIsNamed(String path, String value, String message) {
        set(path, value);

        assertThatThrownBy(this::read).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
    }

    @Test
    void listsAndRecipientsMayBeLeftOut() {
        set("watchlist.sources", null);
        set("notifications.to", null);

        final RuleSet rules = read();

        assertThat(rules.watchlist().screensAgainst("OFAC")).isTrue();
        assertThat(rules.watchlist().screensAgainst(null)).isTrue();
        assertThat(rules.notifications().recipients()).isEmpty();
        assertThat(new RuleSet.WatchlistRules(85, null, null).screensAgainst("OFAC")).isTrue();
        assertThat(new RuleSet.NotifyRules(true, Severity.HIGH, null).recipients()).isEmpty();
    }

    @Test
    void namesAreReadInAnyCaseAndEmptyRecipientsAreDropped() {
        set("watchlist.sources", "{\"ofac\":false}");
        set("amounts.materialAmount", "{\"DEFAULT\":5,\"usd\":7}");
        set("notifications.to", "[\" risk@example.org \",\" \"]");

        final RuleSet rules = read();

        assertThat(rules.watchlist().screensAgainst("Ofac")).isFalse();
        assertThat(rules.rules().materialAmountFor("USD")).isEqualByComparingTo("7");
        assertThat(rules.rules().materialAmountFor(null)).isEqualByComparingTo("5");
        assertThat(rules.notifications().recipients()).containsExactly("risk@example.org");
    }
}
