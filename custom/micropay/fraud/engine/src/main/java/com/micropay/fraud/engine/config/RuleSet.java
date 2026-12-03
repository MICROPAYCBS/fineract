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
package com.micropay.fraud.engine.config;

import com.micropay.fraud.engine.rule.FraudRules;
import com.micropay.fraud.engine.scoring.Severity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The fraud rules one tenant is scored with: the version approved in Fineract (Fraud &gt; Rules), or the fraud.*
 * settings of this engine for a tenant whose rules were never read.
 *
 * @param version
 *            the Fineract version number, null for the engine's own settings
 * @param source
 *            where the rules came from: FINERACT (read on the last sync), CACHE (read earlier, kept in the engine
 *            database) or PROPERTIES (never read)
 */
public record RuleSet(Integer version, Instant effectiveFrom, Source source, FraudEngineProperties.Rules rules,
        FraudEngineProperties.Alerts alerts, AnomalyRules anomaly, FraudEngineProperties.AutoHold autoHold, WatchlistRules watchlist,
        FraudEngineProperties.RiskTiers riskTiers, NotifyRules notifications) {

    /** The layout of the settings this engine understands. */
    public static final int SCHEMA_VERSION = 1;

    public enum Source {
        FINERACT, CACHE, PROPERTIES
    }

    /** The anomaly model's part in the score: whether it counts, the model score it counts from and its most points. */
    public record AnomalyRules(boolean enabled, double alertFrom, int maxScore) {
    }

    /**
     * Watchlist screening: lowest match score that alerts, auto-hold, and the lists screened against (all when not
     * set).
     */
    public record WatchlistRules(int matchThreshold, FraudEngineProperties.WatchlistHold autoHold, Map<String, Boolean> sources) {

        public boolean screensAgainst(String source) {
            return source == null || sources == null || !Boolean.FALSE.equals(sources.get(source.toUpperCase(Locale.ROOT)));
        }
    }

    /**
     * Alert emails: on or off, the lowest severity sent and who gets them (the mail server is set in
     * fraud.notifications).
     */
    public record NotifyRules(boolean enabled, Severity minSeverity, List<String> to) {

        public List<String> recipients() {
            return to == null ? List.of() : to.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
    }

    public RuleSet withSource(Source newSource) {
        return new RuleSet(version, effectiveFrom, newSource, rules, alerts, anomaly, autoHold, watchlist, riskTiers, notifications);
    }

    /** The engine's own fraud.* settings, for a tenant whose rules were never read from Fineract. */
    public static RuleSet fromProperties(FraudEngineProperties p) {
        final FraudEngineProperties.Watchlist w = p.watchlist();
        final Map<String, Boolean> sources = new LinkedHashMap<>();
        sources.put("OFAC", w.ofac().enabled());
        sources.put("UN", w.un().enabled());
        sources.put("EU", w.eu().enabled());
        return new RuleSet(null, null, Source.PROPERTIES, p.rules(), p.alerts(),
                new AnomalyRules(p.anomaly().enabled(), p.anomaly().alertFrom(), 60), p.autoHold(),
                new WatchlistRules(w.matchThreshold(), w.autoHold(), sources), p.riskTiers(),
                new NotifyRules(p.notifications().enabled(), p.notifications().minSeverity(), p.notifications().to()));
    }

    /**
     * The rules of one Fineract version (the settings object of /fraud/rulesets). Checked again here: a version this
     * engine cannot use is refused, and the one in use is kept.
     *
     * @throws IllegalArgumentException
     *             when a setting is missing, of the wrong kind or out of bounds, or the layout is not known
     */
    @SuppressWarnings("unchecked")
    public static RuleSet fromSettings(Map<String, Object> s, Integer version, Instant effectiveFrom, Source source,
            FraudEngineProperties fallback) {
        final int schema = integer(s, "schemaVersion", 1, 1000);
        if (schema != SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "Settings layout " + schema + " is not supported by this engine (it reads " + SCHEMA_VERSION + ")");
        }
        final Map<String, Integer> scores = new LinkedHashMap<>();
        final Set<String> disabled = new LinkedHashSet<>();
        for (String code : FraudRules.ALL) {
            scores.put(code, integer(s, "rules." + code + ".score", 0, 100));
            if (!flag(s, "rules." + code + ".enabled")) {
                disabled.add(code);
            }
        }
        final FraudEngineProperties.Rules rules = new FraudEngineProperties.Rules(amounts(s, "amounts.materialAmount"),
                amounts(s, "amounts.reportingThreshold"), decimal(s, "rules.LARGE_AMOUNT.zScore", 1, 10),
                integer(s, "rules.VELOCITY_HOUR.count", 2, 1000), integer(s, "rules.VELOCITY_DAY.count", 2, 1000),
                integer(s, "rules.DORMANT_REACTIVATION.days", 1, 100_000), decimal(s, "rules.RAPID_IN_OUT.share", 0.01, 1),
                integer(s, "rules.STRUCTURING.count", 1, 1000), integer(s, "rules.NEW_CLIENT_HIGH_VALUE.days", 1, 100_000),
                integer(s, "rules.ODD_HOURS.fromHour", 0, 23), integer(s, "rules.ODD_HOURS.toHour", 0, 24),
                decimal(s, "rules.FIRST_LARGE_AMOUNT.materialMultiple", 1, 1000),
                decimal(s, "rules.NEW_CLIENT_HIGH_VALUE.materialMultiple", 1, 1000), Map.copyOf(scores), Set.copyOf(disabled));
        final FraudEngineProperties.Alerts alerts = new FraudEngineProperties.Alerts(integer(s, "alerts.threshold", 1, 100),
                integer(s, "alerts.mediumFrom", 1, 100), integer(s, "alerts.highFrom", 1, 100));
        if (alerts.mediumFrom() >= alerts.highFrom()) {
            throw new IllegalArgumentException("alerts.mediumFrom must be below alerts.highFrom");
        }
        final Map<String, Boolean> sources = new LinkedHashMap<>();
        if (get(s, "watchlist.sources") instanceof Map<?, ?> map) {
            ((Map<String, Object>) map).forEach((name, on) -> sources.put(name.toUpperCase(Locale.ROOT), Boolean.TRUE.equals(on)));
        }
        final List<String> to = new ArrayList<>();
        if (get(s, "notifications.to") instanceof List<?> list) {
            list.forEach(address -> to.add(String.valueOf(address)));
        }
        final Severity minSeverity;
        try {
            minSeverity = Severity.valueOf(String.valueOf(get(s, "notifications.minSeverity")));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("notifications.minSeverity must be LOW, MEDIUM or HIGH", e);
        }
        return new RuleSet(version, effectiveFrom, source, rules, alerts,
                new AnomalyRules(flag(s, "anomaly.enabled"), decimal(s, "anomaly.alertFrom", 0, 1),
                        integer(s, "anomaly.maxScore", 25, 100)),
                new FraudEngineProperties.AutoHold(flag(s, "autoHold.enabled"), integer(s, "autoHold.minScore", 1, 100)),
                new WatchlistRules(integer(s, "watchlist.matchThreshold", 1, 100),
                        new FraudEngineProperties.WatchlistHold(flag(s, "watchlist.autoHold.enabled"),
                                integer(s, "watchlist.autoHold.minScore", 1, 100)),
                        Map.copyOf(sources)),
                new FraudEngineProperties.RiskTiers(flag(s, "riskTiers.enabled"), fallback.riskTiers().syncIntervalMs(),
                        decimal(s, "riskTiers.materialAmountFactor", 0.01, 1), integer(s, "riskTiers.alertThreshold", 1, 100),
                        decimal(s, "riskTiers.newClientDaysFactor", 1, 10)),
                new NotifyRules(flag(s, "notifications.enabled"), minSeverity, List.copyOf(to)));
    }

    @SuppressWarnings("unchecked")
    private static Object get(Map<String, Object> settings, String path) {
        Object current = settings;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = ((Map<String, Object>) map).get(part);
        }
        return current;
    }

    private static Number number(Map<String, Object> s, String path) {
        final Object value = get(s, path);
        if (value instanceof Number n) {
            return n;
        }
        throw new IllegalArgumentException(path + (value == null ? " is missing" : " must be a number"));
    }

    private static int integer(Map<String, Object> s, String path, int min, int max) {
        final Number n = number(s, path);
        if (n.doubleValue() != Math.rint(n.doubleValue()) || n.doubleValue() < min || n.doubleValue() > max) {
            throw new IllegalArgumentException(path + " must be a whole number from " + min + " to " + max);
        }
        return n.intValue();
    }

    private static double decimal(Map<String, Object> s, String path, double min, double max) {
        final double d = number(s, path).doubleValue();
        if (d < min || d > max) {
            throw new IllegalArgumentException(path + " must be from " + min + " to " + max);
        }
        return d;
    }

    private static boolean flag(Map<String, Object> s, String path) {
        if (get(s, path) instanceof Boolean b) {
            return b;
        }
        throw new IllegalArgumentException(path + " must be true or false");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, BigDecimal> amounts(Map<String, Object> s, String path) {
        if (!(get(s, path) instanceof Map<?, ?> map) || !map.containsKey("DEFAULT")) {
            throw new IllegalArgumentException(path + " must list amounts by currency, with a DEFAULT");
        }
        final Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        ((Map<String, Object>) map).forEach((currency, value) -> {
            if (!(value instanceof Number n) || new BigDecimal(n.toString()).signum() <= 0) {
                throw new IllegalArgumentException(path + "." + currency + " must be an amount above 0");
            }
            amounts.put(currency.toUpperCase(Locale.ROOT), new BigDecimal(n.toString()));
        });
        return Map.copyOf(amounts);
    }
}
