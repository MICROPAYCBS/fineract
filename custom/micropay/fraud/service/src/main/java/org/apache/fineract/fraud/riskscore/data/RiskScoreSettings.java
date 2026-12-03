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
package org.apache.fineract.fraud.riskscore.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Weights (points each factor adds), thresholds, tier bands and review periods of one settings version. Stored as JSON;
 * a key missing from the JSON takes its starting value.
 */
public record RiskScoreSettings(int pepClient, int pepOwner, int countryHigh, int countryMedium, int industryHigh, int industryMedium,
        int industryEdd, int entity, int customerClassHigh, int customerClassMedium, int cashIntensive, int cashSharePercent,
        int turnoverAboveExpected, int lookbackDays, int openAlert, int confirmedAlert, int watchlistMatch, int blacklist, int newCustomer,
        int newCustomerMonths, int mediumFrom, int highFrom, boolean veryHighOnHardTrigger, int reviewMonthsLow, int reviewMonthsMedium,
        int reviewMonthsHigh) {

    /** The bounds of each whole-number setting, in display order. */
    public static final Map<String, int[]> INT_BOUNDS;
    public static final String VERY_HIGH_ON_HARD_TRIGGER = "veryHighOnHardTrigger";

    static {
        final Map<String, int[]> bounds = new LinkedHashMap<>();
        for (String points : new String[] { "pepClient", "pepOwner", "countryHigh", "countryMedium", "industryHigh", "industryMedium",
                "industryEdd", "entity", "customerClassHigh", "customerClassMedium", "cashIntensive", "turnoverAboveExpected", "openAlert",
                "confirmedAlert", "watchlistMatch", "blacklist", "newCustomer" }) {
            bounds.put(points, new int[] { 0, 100 });
        }
        bounds.put("cashSharePercent", new int[] { 1, 100 });
        bounds.put("lookbackDays", new int[] { 7, 366 });
        bounds.put("newCustomerMonths", new int[] { 0, 60 });
        bounds.put("mediumFrom", new int[] { 1, 99 });
        bounds.put("highFrom", new int[] { 2, 100 });
        bounds.put("reviewMonthsLow", new int[] { 1, 120 });
        bounds.put("reviewMonthsMedium", new int[] { 1, 120 });
        bounds.put("reviewMonthsHigh", new int[] { 1, 120 });
        INT_BOUNDS = java.util.Collections.unmodifiableMap(bounds);
    }

    public static final RiskScoreSettings DEFAULTS = new RiskScoreSettings(25, 20, 20, 10, 15, 7, 5, 5, 10, 0, 10, 60, 10, 90, 10, 20, 15,
            30, 5, 6, 30, 60, true, 36, 24, 12);

    public RiskTier tierFor(int score) {
        if (score >= highFrom) {
            return RiskTier.HIGH;
        }
        return score >= mediumFrom ? RiskTier.MEDIUM : RiskTier.LOW;
    }

    public int reviewMonths(RiskTier tier) {
        return switch (tier) {
            case LOW -> reviewMonthsLow;
            case MEDIUM -> reviewMonthsMedium;
            case HIGH, VERY_HIGH -> reviewMonthsHigh;
        };
    }

    public Map<String, Object> toMap() {
        final Map<String, Object> map = new LinkedHashMap<>();
        final int[] values = { pepClient, pepOwner, countryHigh, countryMedium, industryHigh, industryMedium, industryEdd, entity,
                customerClassHigh, customerClassMedium, cashIntensive, turnoverAboveExpected, openAlert, confirmedAlert, watchlistMatch,
                blacklist, newCustomer, cashSharePercent, lookbackDays, newCustomerMonths, mediumFrom, highFrom, reviewMonthsLow,
                reviewMonthsMedium, reviewMonthsHigh };
        int i = 0;
        for (String key : INT_BOUNDS.keySet()) {
            map.put(key, values[i++]);
        }
        map.put(VERY_HIGH_ON_HARD_TRIGGER, veryHighOnHardTrigger);
        return map;
    }

    public String toJson() {
        final JsonObject json = new JsonObject();
        toMap().forEach((key, value) -> {
            if (value instanceof Boolean b) {
                json.addProperty(key, b);
            } else {
                json.addProperty(key, (Integer) value);
            }
        });
        return json.toString();
    }

    public static RiskScoreSettings fromJson(String json) {
        final JsonObject object = json == null || json.isBlank() ? new JsonObject() : JsonParser.parseString(json).getAsJsonObject();
        return fromMap(object, DEFAULTS.toMap());
    }

    /** Values from {@code object} where present, else from {@code fallback} (a {@link #toMap()} result). */
    public static RiskScoreSettings fromMap(JsonObject object, Map<String, Object> fallback) {
        final Map<String, Integer> ints = new LinkedHashMap<>();
        for (String key : INT_BOUNDS.keySet()) {
            final JsonElement element = object.get(key);
            ints.put(key, element != null && !element.isJsonNull() ? element.getAsInt() : (Integer) fallback.get(key));
        }
        final JsonElement hard = object.get(VERY_HIGH_ON_HARD_TRIGGER);
        final boolean veryHigh = hard != null && !hard.isJsonNull() ? hard.getAsBoolean()
                : (Boolean) fallback.get(VERY_HIGH_ON_HARD_TRIGGER);
        return new RiskScoreSettings(ints.get("pepClient"), ints.get("pepOwner"), ints.get("countryHigh"), ints.get("countryMedium"),
                ints.get("industryHigh"), ints.get("industryMedium"), ints.get("industryEdd"), ints.get("entity"),
                ints.get("customerClassHigh"), ints.get("customerClassMedium"), ints.get("cashIntensive"), ints.get("cashSharePercent"),
                ints.get("turnoverAboveExpected"), ints.get("lookbackDays"), ints.get("openAlert"), ints.get("confirmedAlert"),
                ints.get("watchlistMatch"), ints.get("blacklist"), ints.get("newCustomer"), ints.get("newCustomerMonths"),
                ints.get("mediumFrom"), ints.get("highFrom"), veryHigh, ints.get("reviewMonthsLow"), ints.get("reviewMonthsMedium"),
                ints.get("reviewMonthsHigh"));
    }
}
