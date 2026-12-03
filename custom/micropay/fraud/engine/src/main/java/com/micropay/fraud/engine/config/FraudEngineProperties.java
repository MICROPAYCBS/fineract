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

import com.micropay.fraud.engine.scoring.Severity;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All tunable settings of the engine, under the {@code fraud.*} prefix.
 */
@ConfigurationProperties(prefix = "fraud")
public record FraudEngineProperties(@DefaultValue("Africa/Kampala") ZoneId timeZone, @DefaultValue Kafka kafka, @DefaultValue Alerts alerts,
        @DefaultValue Rules rules, @DefaultValue Anomaly anomaly, @DefaultValue Fineract fineract, @DefaultValue AutoHold autoHold,
        @DefaultValue Api api, @DefaultValue Watchlist watchlist, @DefaultValue Notify notifications, @DefaultValue RiskTiers riskTiers,
        @DefaultValue RuleSets ruleSets) {

    /**
     * Reading the fraud rules from Fineract (/fraud/rulesets/effective) for each tenant in fraud.watchlist.tenants
     * every sync-interval-ms. The last version read is kept in the engine database and used while Fineract cannot be
     * reached; the fraud.* values here apply only to a tenant whose rules were never read. stale-after-ms: how long
     * without a successful read before the status shows the rules as stale.
     */
    public record RuleSets(@DefaultValue("true") boolean enabled, @DefaultValue("60000") long syncIntervalMs,
            @DefaultValue("300000") long staleAfterMs) {
    }

    public record Kafka(@DefaultValue("external-events") String topic, @DefaultValue("fraud-engine") String groupId,
            @DefaultValue("true") boolean enabled) {
    }

    /**
     * Risk scores run 0 to 100. A transaction at or above {@code threshold} raises an alert.
     */
    public record Alerts(@DefaultValue("40") int threshold, @DefaultValue("60") int mediumFrom, @DefaultValue("80") int highFrom) {
    }

    /**
     * Amounts are per currency code (set in fraud-engine.properties); {@code DEFAULT} applies to any currency not
     * listed. {@code materialAmount} is the smallest amount worth an alert; {@code reportingThreshold} is the
     * regulatory large transaction reporting limit that structuring tries to stay under.
     */
    public record Rules(Map<String, BigDecimal> materialAmount, Map<String, BigDecimal> reportingThreshold,
            @DefaultValue("4.0") double largeAmountZScore, @DefaultValue("10") int velocityPerHour, @DefaultValue("30") int velocityPerDay,
            @DefaultValue("180") int dormantDays, @DefaultValue("0.8") double rapidOutShare, @DefaultValue("3") int structuringCount,
            @DefaultValue("30") int newClientDays, @DefaultValue("0") int oddHoursFrom, @DefaultValue("5") int oddHoursTo,
            @DefaultValue("5") double firstLargeMultiple, @DefaultValue("5") double newClientMultiple, Map<String, Integer> scores,
            Set<String> disabled) {

        private static final BigDecimal FALLBACK_MATERIAL_AMOUNT = BigDecimal.valueOf(1_000_000);
        private static final BigDecimal FALLBACK_REPORTING_THRESHOLD = BigDecimal.valueOf(20_000_000);

        public BigDecimal materialAmountFor(String currency) {
            return lookup(materialAmount, currency, FALLBACK_MATERIAL_AMOUNT);
        }

        public BigDecimal reportingThresholdFor(String currency) {
            return lookup(reportingThreshold, currency, FALLBACK_REPORTING_THRESHOLD);
        }

        /** The points a rule adds, from the fraud rules in force; the rule's built-in points when none is set. */
        public int scoreFor(String code, int builtIn) {
            final Integer score = scores == null ? null : scores.get(code);
            return score != null ? score : builtIn;
        }

        public boolean isEnabled(String code) {
            return disabled == null || !disabled.contains(code);
        }

        /** Whether the hour (0 to 23) falls in the odd hours window; a window may run past midnight (from 22 to 5). */
        public boolean isOddHour(int hour) {
            return oddHoursFrom < oddHoursTo ? hour >= oddHoursFrom && hour < oddHoursTo : hour >= oddHoursFrom || hour < oddHoursTo;
        }

        /**
         * These rules with the material amount (each currency and the fallback) scaled by {@code materialAmountFactor}
         * and the new-client window by {@code newClientDaysFactor}.
         */
        public Rules tightened(double materialAmountFactor, double newClientDaysFactor) {
            final Map<String, BigDecimal> scaled = new java.util.LinkedHashMap<>();
            final BigDecimal factor = BigDecimal.valueOf(materialAmountFactor);
            if (materialAmount != null) {
                materialAmount.forEach((currency, amount) -> scaled.put(currency, amount.multiply(factor)));
            }
            scaled.putIfAbsent("DEFAULT", FALLBACK_MATERIAL_AMOUNT.multiply(factor));
            return new Rules(scaled, reportingThreshold, largeAmountZScore, velocityPerHour, velocityPerDay, dormantDays, rapidOutShare,
                    structuringCount, (int) Math.round(newClientDays * newClientDaysFactor), oddHoursFrom, oddHoursTo, firstLargeMultiple,
                    newClientMultiple, scores, disabled);
        }

        private static BigDecimal lookup(Map<String, BigDecimal> amounts, String currency, BigDecimal fallback) {
            if (amounts == null) {
                return fallback;
            }
            final BigDecimal amount = currency == null ? null : amounts.get(currency);
            return amount != null ? amount : amounts.getOrDefault("DEFAULT", fallback);
        }
    }

    /**
     * Customer risk tiers from Fineract's risk scoring. A customer whose tier in effect is HIGH or VERY_HIGH gets
     * tighter transaction rules: the material amount times {@code materialAmountFactor}, alerts from
     * {@code alertThreshold} (never above the usual threshold) and the new-client window times
     * {@code newClientDaysFactor}. When {@code fraud.fineract.enabled} is on, the engine reports each customer's alert
     * counts to Fineract (which rescores them) and picks up tier changes every {@code syncIntervalMs}, for the tenants
     * in {@code fraud.watchlist.tenants}.
     */
    public record RiskTiers(@DefaultValue("true") boolean enabled, @DefaultValue("60000") long syncIntervalMs,
            @DefaultValue("0.5") double materialAmountFactor, @DefaultValue("30") int alertThreshold,
            @DefaultValue("2.0") double newClientDaysFactor) {
    }

    /**
     * Isolation forest settings. The model only scores once a tenant has {@code minTrainingSamples} transactions.
     */
    public record Anomaly(@DefaultValue("true") boolean enabled, @DefaultValue("100") int trees, @DefaultValue("256") int sampleSize,
            @DefaultValue("500") int minTrainingSamples, @DefaultValue("20000") int maxTrainingSamples,
            @DefaultValue("0.62") double alertFrom, @DefaultValue("21600000") long retrainIntervalMs) {
    }

    /**
     * How the engine reaches Fineract: to find the client behind an account, and to place holds when auto-hold is on.
     */
    public record Fineract(@DefaultValue("false") boolean enabled,
            @DefaultValue("https://localhost:8443/fineract-provider/api/v1") String baseUrl, @DefaultValue("") String username,
            @DefaultValue("") String password) {
    }

    /**
     * Off by default: the baseline is to alert, not to block. When on, alerts at {@code minScore} or above put a fraud
     * hold on the account through Fineract's /fraud/holds API.
     */
    public record AutoHold(@DefaultValue("false") boolean enabled, @DefaultValue("90") int minScore) {
    }

    /**
     * The alerts API is closed unless {@code key} is set; callers send it in the X-API-Key header.
     */
    public record Api(@DefaultValue("") String key) {
    }

    /**
     * Watchlist screening. Clients are screened when Fineract reports them created or activated, and all clients again
     * after each refresh ({@code refreshCron}, in {@code fraud.time-zone}). A name scoring {@code matchThreshold} (0 to
     * 100) or more against a listed name raises an alert. {@code files} maps a list name to a local CSV file.
     *
     * @param tenants
     *            the Fineract tenants whose clients the nightly run copies from Fineract when {@code syncClients} is on
     * @param loadOnStartup
     *            run at startup when a configured list was never loaded, instead of waiting for the night
     * @param minRetainedShare
     *            a downloaded list with fewer entries than this share of the stored one is refused as a likely broken
     *            download
     */
    public record Watchlist(@DefaultValue("true") boolean enabled, @DefaultValue("85") int matchThreshold,
            @DefaultValue("0 0 2 * * *") String refreshCron, @DefaultValue Feed ofac, @DefaultValue Feed un, @DefaultValue Feed eu,
            Map<String, String> files, @DefaultValue("0.5") double minRetainedShare, @DefaultValue("true") boolean syncClients,
            @DefaultValue("default") List<String> tenants, @DefaultValue WatchlistHold autoHold,
            @DefaultValue("true") boolean loadOnStartup) {

        public Map<String, String> files() {
            return files == null ? Map.of() : files;
        }
    }

    /**
     * One published list. The URLs are set in fraud-engine.properties.
     */
    public record Feed(@DefaultValue("true") boolean enabled, String url) {
    }

    /**
     * Off by default. When on, a watchlist alert at {@code minScore} or above puts a fraud hold on the client.
     */
    public record WatchlistHold(@DefaultValue("false") boolean enabled, @DefaultValue("95") int minScore) {
    }

    /**
     * Off by default. When on, each new alert at {@code minSeverity} or above is emailed to {@code to} (a
     * comma-separated list in FRAUD_NOTIFY_TO). {@code alertUrl} is the staff app's address for one alert, with
     * {@code {id}} where the id goes, for example https://cbs.example.com/fraud/alerts/{id}; blank leaves the link out.
     */
    public record Notify(@DefaultValue("false") boolean enabled, List<String> to, @DefaultValue("") String from,
            @DefaultValue("HIGH") Severity minSeverity, @DefaultValue("") String alertUrl, @DefaultValue Smtp smtp) {
    }

    /**
     * The mail server for alert emails. {@code startTls} upgrades a plain connection (port 587); {@code ssl} connects
     * over TLS from the start (port 465). No username means no login.
     */
    public record Smtp(@DefaultValue("") String host, @DefaultValue("587") int port, @DefaultValue("") String username,
            @DefaultValue("") String password, @DefaultValue("true") boolean startTls, @DefaultValue("false") boolean ssl,
            @DefaultValue("10000") int timeoutMs) {
    }
}
