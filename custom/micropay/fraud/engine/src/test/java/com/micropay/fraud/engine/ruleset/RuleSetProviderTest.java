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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.fineract.FineractClient;
import com.micropay.fraud.engine.rule.FraudRules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import tools.jackson.databind.json.JsonMapper;

class RuleSetProviderTest {

    static final Instant NOW = Instant.parse("2026-12-03T09:00:00Z");

    private final JsonMapper json = JsonMapper.builder().build();
    private final RuleSetCacheRepository cache = mock(RuleSetCacheRepository.class);
    private MutableClock clock;
    private RuleSetProvider underTest;

    /** The settings of version 1 as Fineract seeds them: the engine must read exactly what Fineract stores. */
    static String seededSettings() throws IOException {
        final Path file = Path.of("..", "starter", "src", "main", "resources", "db", "custom-changelog",
                "micropay_fraud_0008_fraud_rule_sets.xml");
        final Matcher seed = Pattern.compile("name=\"settings\" value='([^']+)'").matcher(Files.readString(file, StandardCharsets.UTF_8));
        assertThat(seed.find()).isTrue();
        return seed.group(1);
    }

    static FraudEngineProperties properties() {
        return new Binder(new MapConfigurationPropertySource(Map.of("fraud.alerts.threshold", "40"))).bindOrCreate("fraud",
                FraudEngineProperties.class);
    }

    static String payload(String settings, int version, String effectiveFrom, String nextSettings, Integer nextVersion,
            String nextEffectiveFrom) {
        final String current = "{\"versionNo\":" + version + ",\"effectiveFrom\":\"" + effectiveFrom + "\",\"settings\":" + settings + "}";
        final String next = nextVersion == null ? "null"
                : "{\"versionNo\":" + nextVersion + ",\"effectiveFrom\":\"" + nextEffectiveFrom + "\",\"settings\":" + nextSettings + "}";
        return "{\"current\":" + current + ",\"next\":" + next + ",\"serverTime\":\"2026-12-03T09:00:00Z\"}";
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock(NOW);
        when(cache.find(anyString())).thenReturn(Optional.empty());
        underTest = new RuleSetProvider(properties(), cache, json, clock);
    }

    @Test
    void theSeededVersionScoresLikeTheEngineSettings() throws IOException {
        underTest.accept("default", payload(seededSettings(), 1, "2000-01-01T00:00Z", null, null, null));
        final RuleSet fromFineract = underTest.forTenant("default");
        final RuleSet engine = RuleSet.fromProperties(properties());

        assertThat(fromFineract.version()).isEqualTo(1);
        assertThat(fromFineract.source()).isEqualTo(RuleSet.Source.FINERACT);
        assertThat(fromFineract.alerts()).isEqualTo(engine.alerts());
        assertThat(fromFineract.autoHold()).isEqualTo(engine.autoHold());
        // the amounts as in fraud-engine.properties
        assertThat(fromFineract.rules().materialAmountFor("UGX")).isEqualByComparingTo("1000000");
        assertThat(fromFineract.rules().materialAmountFor("USD")).isEqualByComparingTo("300");
        assertThat(fromFineract.rules().reportingThresholdFor("USD")).isEqualByComparingTo("10000");
        assertThat(fromFineract.rules().reportingThresholdFor("UGX")).isEqualByComparingTo("20000000");
        assertThat(fromFineract.rules().velocityPerHour()).isEqualTo(engine.rules().velocityPerHour());
        assertThat(fromFineract.rules().dormantDays()).isEqualTo(engine.rules().dormantDays());
        assertThat(fromFineract.rules().scoreFor(FraudRules.STRUCTURING, 0)).isEqualTo(60);
        assertThat(fromFineract.watchlist().matchThreshold()).isEqualTo(engine.watchlist().matchThreshold());
        assertThat(fromFineract.anomaly()).isEqualTo(engine.anomaly());
        assertThat(fromFineract.riskTiers()).isEqualTo(engine.riskTiers());
        verify(cache).save(eq("default"), anyString(), eq(NOW));
    }

    @Test
    void aTenantNeverReadUsesTheEngineSettings() {
        final RuleSet rules = underTest.forTenant("other");
        assertThat(rules.source()).isEqualTo(RuleSet.Source.PROPERTIES);
        assertThat(rules.version()).isNull();
        assertThat(underTest.status("other").stale()).isTrue();
    }

    @Test
    void aScheduledVersionTakesOverAtItsTimeWithoutAnotherRead() throws IOException {
        final String lower = seededSettings().replace("\"threshold\":40", "\"threshold\":30");
        underTest.accept("default", payload(seededSettings(), 1, "2000-01-01T00:00Z", lower, 2, "2026-12-03T09:05:00Z"));
        assertThat(underTest.forTenant("default").version()).isEqualTo(1);
        assertThat(underTest.status("default").nextVersionNo()).isEqualTo(2);

        clock.now = Instant.parse("2026-12-03T09:05:00Z");
        final RuleSet after = underTest.forTenant("default");
        assertThat(after.version()).isEqualTo(2);
        assertThat(after.alerts().threshold()).isEqualTo(30);
        assertThat(underTest.status("default").nextVersionNo()).isNull();
    }

    @Test
    void afterARestartTheCachedVersionIsUsedUntilFineractAnswers() throws IOException {
        final String cached = payload(seededSettings().replace("\"threshold\":40", "\"threshold\":35"), 4, "2026-12-01T00:00Z", null, null,
                null);
        when(cache.find("default")).thenReturn(Optional.of(new RuleSetCacheRepository.Cached("default", cached, NOW.minusSeconds(3600))));
        final RuleSetProvider restarted = new RuleSetProvider(properties(), cache, json, clock);
        restarted.failed("default", "Connection refused");

        final RuleSet rules = restarted.forTenant("default");
        assertThat(rules.version()).isEqualTo(4);
        assertThat(rules.source()).isEqualTo(RuleSet.Source.CACHE);
        assertThat(rules.alerts().threshold()).isEqualTo(35);
        final RuleSetStatus status = restarted.status("default");
        assertThat(status.lastError()).isEqualTo("Connection refused");
        assertThat(status.stale()).isTrue();
    }

    @Test
    void rulesTheEngineCannotUseAreRefusedAndTheOnesInUseStay() throws IOException {
        underTest.accept("default", payload(seededSettings(), 1, "2000-01-01T00:00Z", null, null, null));
        assertThatThrownBy(() -> underTest.accept("default",
                payload(seededSettings().replace("\"schemaVersion\":1", "\"schemaVersion\":2"), 2, "2026-12-03T08:00Z", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("layout 2");
        assertThatThrownBy(() -> underTest.accept("default",
                payload(seededSettings().replace("\"score\":60", "\"score\":160"), 2, "2026-12-03T08:00Z", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("rules.STRUCTURING.score");
        assertThat(underTest.forTenant("default").version()).isEqualTo(1);
        verify(cache, never()).save(eq("default"), org.mockito.ArgumentMatchers.contains("\"schemaVersion\":2"),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void switchedOffRulesAndChangedPointsAreRead() throws IOException {
        final String changed = seededSettings().replace("\"ODD_HOURS\":{\"enabled\":true", "\"ODD_HOURS\":{\"enabled\":false")
                .replace("\"RAPID_IN_OUT\":{\"enabled\":true,\"score\":55", "\"RAPID_IN_OUT\":{\"enabled\":true,\"score\":70")
                .replace("\"sources\":{\"OFAC\":true,\"UN\":true,\"EU\":true}", "\"sources\":{\"OFAC\":true,\"UN\":true,\"EU\":false}");
        underTest.accept("default", payload(changed, 3, "2026-12-03T08:00Z", null, null, null));
        final RuleSet rules = underTest.forTenant("default");
        assertThat(rules.rules().isEnabled(FraudRules.ODD_HOURS)).isFalse();
        assertThat(rules.rules().isEnabled(FraudRules.LARGE_AMOUNT)).isTrue();
        assertThat(rules.rules().scoreFor(FraudRules.RAPID_IN_OUT, 55)).isEqualTo(70);
        assertThat(rules.watchlist().screensAgainst("EU")).isFalse();
        assertThat(rules.watchlist().screensAgainst("OFAC")).isTrue();
        assertThat(rules.watchlist().screensAgainst("LOCAL")).isTrue();
    }

    static final class MutableClock extends Clock {

        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void anAnswerThatHoldsNoUsableVersionIsRefused() throws IOException {
        final String noSettings = "{\"current\":{\"versionNo\":2,\"settings\":null}}";
        for (String answer : new String[] { "not json", "[]", "null", noSettings,
                payload(seededSettings(), 2, "tomorrow", null, null, null) }) {
            assertThatThrownBy(() -> underTest.accept("default", answer)).as(answer).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(underTest.forTenant("default").source()).isEqualTo(RuleSet.Source.PROPERTIES);
        verify(cache, never()).save(anyString(), anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void aVersionMayComeWithoutNumberAndTime() throws IOException {
        underTest.accept("default", "{\"current\":{\"settings\":" + seededSettings() + "}}");

        assertThat(underTest.forTenant("default").source()).isEqualTo(RuleSet.Source.FINERACT);
        assertThat(underTest.status("default").versionNo()).isNull();
        assertThat(underTest.status("default").effectiveFrom()).isNull();
    }

    @Test
    void aKeptVersionThatCannotBeReadLeavesTheEngineSettings() {
        when(cache.find("broken")).thenReturn(Optional.of(new RuleSetCacheRepository.Cached("broken", "{", NOW)));
        when(cache.find("down")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("down"));

        assertThat(underTest.forTenant("broken").source()).isEqualTo(RuleSet.Source.PROPERTIES);
        assertThat(underTest.forTenant("down").source()).isEqualTo(RuleSet.Source.PROPERTIES);
        assertThat(underTest.forTenant(null).source()).as("the default tenant").isEqualTo(RuleSet.Source.PROPERTIES);
        assertThat(underTest.status()).extracting(RuleSetStatus::tenantId).containsExactly("broken", "default", "down");
    }

    @Test
    void rulesNotReadForAWhileAreStale() throws IOException {
        underTest.accept("default", payload(seededSettings(), 1, "2000-01-01T00:00Z", null, null, null));
        assertThat(underTest.status("default").stale()).isFalse();

        clock.now = NOW.plusMillis(properties().ruleSets().staleAfterMs() + 1);
        assertThat(underTest.status("default").stale()).isTrue();
    }

    @Test
    void oneTenantsBadAnswerDoesNotStopTheOthers() throws IOException {
        final FineractClient fineract = mock(FineractClient.class);
        final FraudEngineProperties two = new Binder(new MapConfigurationPropertySource(Map.of("fraud.watchlist.tenants", "a,b,c,d")))
                .bindOrCreate("fraud", FraudEngineProperties.class);
        final RuleSetSync sync = new RuleSetSync(two, fineract, underTest);
        sync.run();
        verify(fineract, never()).effectiveRuleSets(anyString());

        when(fineract.isEnabled()).thenReturn(true);
        when(fineract.effectiveRuleSets("a")).thenReturn("null");
        when(fineract.effectiveRuleSets("b")).thenReturn(" ");
        when(fineract.effectiveRuleSets("c")).thenThrow(new org.springframework.web.client.ResourceAccessException("refused"));
        when(fineract.effectiveRuleSets("d")).thenReturn(payload(seededSettings(), 5, "2000-01-01T00:00Z", null, null, null));
        sync.run();

        assertThat(underTest.forTenant("d").version()).isEqualTo(5);
        assertThat(underTest.status("a").lastError()).isNotBlank();
        assertThat(underTest.status("b").lastError()).contains("no fraud rules");
        assertThat(underTest.status("c").lastError()).contains("refused");
    }
}
