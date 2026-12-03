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
package org.apache.fineract.fraud.ruleset.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The settings of one fraud rule set version: each engine rule's switch, score and parameters, amounts per currency,
 * alert levels, the anomaly model's part, auto-hold, watchlist screening, high-risk customers, notifications and the
 * large cash report. Stored as nested JSON; {@link #DEFINITIONS} lists every fixed setting with its bounds and starting
 * value, and {@link #MAPS} the settings keyed by currency or list name.
 */
public final class FraudRuleSettings {

    /** The version of this layout, stored with the settings so the engine can refuse one it does not know. */
    public static final int SCHEMA_VERSION = 1;
    public static final String SCHEMA_VERSION_KEY = "schemaVersion";
    public static final String DEFAULT_KEY = "DEFAULT";

    public static final String MATERIAL_AMOUNT = "amounts.materialAmount";
    public static final String REPORTING_THRESHOLD = "amounts.reportingThreshold";
    public static final String WATCHLIST_SOURCES = "watchlist.sources";
    public static final String NOTIFY_TO = "notifications.to";

    /** The engine's rules, in display order. */
    public static final List<String> RULES = List.of("LARGE_AMOUNT", "FIRST_LARGE_AMOUNT", "VELOCITY_HOUR", "VELOCITY_DAY",
            "DORMANT_REACTIVATION", "RAPID_IN_OUT", "STRUCTURING", "NEW_CLIENT_HIGH_VALUE", "ODD_HOURS");

    public static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000000000");
    public static final int MAX_RECIPIENTS = 20;

    private static final Pattern CURRENCY_KEY = Pattern.compile("[A-Z]{3}|" + DEFAULT_KEY);
    private static final Pattern SOURCE_KEY = Pattern.compile("[A-Z][A-Z0-9_]{0,29}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s,;]+@[^@\\s,;]+\\.[^@\\s,;]+");

    public enum Kind {
        INTEGER, DECIMAL, BOOLEAN, CHOICE, EMAILS
    }

    /** One fixed setting: its dotted path, kind, bounds (numbers) or choices, and starting value. */
    public record Definition(String path, Kind kind, BigDecimal min, BigDecimal max, List<String> choices, Object start) {

        static Definition integer(String path, int min, int max, int start) {
            return new Definition(path, Kind.INTEGER, BigDecimal.valueOf(min), BigDecimal.valueOf(max), List.of(), start);
        }

        static Definition decimal(String path, String min, String max, String start) {
            return new Definition(path, Kind.DECIMAL, new BigDecimal(min), new BigDecimal(max), List.of(), new BigDecimal(start));
        }

        static Definition flag(String path, boolean start) {
            return new Definition(path, Kind.BOOLEAN, null, null, List.of(), start);
        }

        static Definition choice(String path, String start, String... choices) {
            return new Definition(path, Kind.CHOICE, null, null, List.of(choices), start);
        }
    }

    /** A setting keyed by currency (amounts) or by list name (watchlist sources). */
    public record MapDefinition(String path, Kind kind, Pattern keys, Map<String, Object> start, boolean defaultRequired) {
    }

    public static final List<Definition> DEFINITIONS;
    public static final List<MapDefinition> MAPS;
    private static final Map<String, Definition> BY_PATH;

    static {
        final List<Definition> d = new ArrayList<>();
        d.add(Definition.integer("alerts.threshold", 1, 100, 40));
        d.add(Definition.integer("alerts.mediumFrom", 1, 100, 60));
        d.add(Definition.integer("alerts.highFrom", 1, 100, 80));
        rule(d, "LARGE_AMOUNT", 45);
        d.add(Definition.decimal("rules.LARGE_AMOUNT.zScore", "1", "10", "4.0"));
        rule(d, "FIRST_LARGE_AMOUNT", 35);
        d.add(Definition.decimal("rules.FIRST_LARGE_AMOUNT.materialMultiple", "1", "100", "5"));
        rule(d, "VELOCITY_HOUR", 40);
        d.add(Definition.integer("rules.VELOCITY_HOUR.count", 2, 1000, 10));
        rule(d, "VELOCITY_DAY", 30);
        d.add(Definition.integer("rules.VELOCITY_DAY.count", 2, 1000, 30));
        rule(d, "DORMANT_REACTIVATION", 50);
        d.add(Definition.integer("rules.DORMANT_REACTIVATION.days", 30, 1095, 180));
        rule(d, "RAPID_IN_OUT", 55);
        d.add(Definition.decimal("rules.RAPID_IN_OUT.share", "0.1", "1", "0.8"));
        rule(d, "STRUCTURING", 60);
        d.add(Definition.integer("rules.STRUCTURING.count", 2, 20, 3));
        rule(d, "NEW_CLIENT_HIGH_VALUE", 35);
        d.add(Definition.integer("rules.NEW_CLIENT_HIGH_VALUE.days", 1, 365, 30));
        d.add(Definition.decimal("rules.NEW_CLIENT_HIGH_VALUE.materialMultiple", "1", "100", "5"));
        rule(d, "ODD_HOURS", 20);
        d.add(Definition.integer("rules.ODD_HOURS.fromHour", 0, 23, 0));
        d.add(Definition.integer("rules.ODD_HOURS.toHour", 0, 24, 5));
        d.add(Definition.flag("anomaly.enabled", true));
        d.add(Definition.decimal("anomaly.alertFrom", "0.5", "0.95", "0.62"));
        d.add(Definition.integer("anomaly.maxScore", 25, 100, 60));
        d.add(Definition.flag("autoHold.enabled", false));
        d.add(Definition.integer("autoHold.minScore", 1, 100, 90));
        d.add(Definition.integer("watchlist.matchThreshold", 50, 100, 85));
        d.add(Definition.flag("watchlist.autoHold.enabled", false));
        d.add(Definition.integer("watchlist.autoHold.minScore", 50, 100, 95));
        d.add(Definition.flag("riskTiers.enabled", true));
        d.add(Definition.decimal("riskTiers.materialAmountFactor", "0.1", "1", "0.5"));
        d.add(Definition.integer("riskTiers.alertThreshold", 1, 100, 30));
        d.add(Definition.decimal("riskTiers.newClientDaysFactor", "1", "5", "2.0"));
        d.add(Definition.flag("notifications.enabled", false));
        d.add(Definition.choice("notifications.minSeverity", "HIGH", "LOW", "MEDIUM", "HIGH"));
        d.add(new Definition(NOTIFY_TO, Kind.EMAILS, null, null, List.of(), List.of()));
        d.add(Definition.flag("largeCash.aggregateDaily", true));
        d.add(Definition.choice("largeCash.period", "DAILY", "DAILY", "WEEKLY", "MONTHLY"));
        d.add(Definition.integer("largeCash.dueWorkingDays", 1, 30, 5));
        DEFINITIONS = List.copyOf(d);
        final Map<String, Definition> byPath = new LinkedHashMap<>();
        DEFINITIONS.forEach(def -> byPath.put(def.path(), def));
        BY_PATH = Collections.unmodifiableMap(byPath);

        final Map<String, Object> material = new LinkedHashMap<>();
        material.put("UGX", new BigDecimal("1000000"));
        material.put("KES", new BigDecimal("40000"));
        material.put("USD", new BigDecimal("300"));
        material.put(DEFAULT_KEY, new BigDecimal("1000000"));
        final Map<String, Object> reporting = new LinkedHashMap<>();
        reporting.put("UGX", new BigDecimal("20000000"));
        reporting.put("KES", new BigDecimal("1000000"));
        reporting.put("USD", new BigDecimal("10000"));
        reporting.put(DEFAULT_KEY, new BigDecimal("20000000"));
        final Map<String, Object> sources = new LinkedHashMap<>();
        sources.put("OFAC", true);
        sources.put("UN", true);
        sources.put("EU", true);
        MAPS = List.of(new MapDefinition(MATERIAL_AMOUNT, Kind.DECIMAL, CURRENCY_KEY, material, true),
                new MapDefinition(REPORTING_THRESHOLD, Kind.DECIMAL, CURRENCY_KEY, reporting, true),
                new MapDefinition(WATCHLIST_SOURCES, Kind.BOOLEAN, SOURCE_KEY, sources, false));
    }

    private static void rule(List<Definition> d, String code, int score) {
        d.add(Definition.flag("rules." + code + ".enabled", true));
        d.add(Definition.integer("rules." + code + ".score", 0, 100, score));
    }

    /** The starting values: today's engine and large cash settings. */
    public static final FraudRuleSettings DEFAULTS = new FraudRuleSettings(startingJson());

    private final JsonObject json;

    private FraudRuleSettings(JsonObject json) {
        this.json = json;
    }

    public static FraudRuleSettings fromJson(String value) {
        final JsonObject parsed = value == null || value.isBlank() ? new JsonObject() : JsonParser.parseString(value).getAsJsonObject();
        final JsonObject start = startingJson();
        for (MapDefinition map : MAPS) {
            // a stored list of currencies or sources replaces the starting one instead of adding to it
            if (new FraudRuleSettings(parsed).get(map.path()) != null) {
                final JsonObject parent = start.getAsJsonObject(map.path().substring(0, map.path().indexOf('.')));
                parent.remove(map.path().substring(map.path().indexOf('.') + 1));
            }
        }
        return new FraudRuleSettings(merge(start, parsed));
    }

    /** These settings with the changes applied; a null value removes a currency or list entry. Not validated. */
    public FraudRuleSettings with(JsonObject changes) {
        return new FraudRuleSettings(merge(json.deepCopy(), changes));
    }

    public String toJson() {
        return json.toString();
    }

    public JsonObject json() {
        return json.deepCopy();
    }

    /** The settings as plain maps, lists, numbers and booleans, for the API. */
    public Map<String, Object> toMap() {
        @SuppressWarnings("unchecked")
        final Map<String, Object> map = (Map<String, Object>) plain(json);
        return map;
    }

    /** Every leaf as a dotted path, in stored order. */
    public Map<String, JsonElement> flatten() {
        final Map<String, JsonElement> out = new LinkedHashMap<>();
        flatten("", json, out);
        return out;
    }

    public static Definition definition(String path) {
        return BY_PATH.get(path);
    }

    public static MapDefinition mapDefinitionOf(String path) {
        for (MapDefinition map : MAPS) {
            if (path.startsWith(map.path() + ".")) {
                return map;
            }
        }
        return null;
    }

    public JsonElement get(String path) {
        JsonElement current = json;
        for (String part : path.split("\\.")) {
            if (current == null || !current.isJsonObject()) {
                return null;
            }
            current = current.getAsJsonObject().get(part);
        }
        return current;
    }

    public int integer(String path) {
        return get(path).getAsInt();
    }

    public boolean flag(String path) {
        return get(path).getAsBoolean();
    }

    public String text(String path) {
        return get(path).getAsString();
    }

    /** The amount for the currency, or the DEFAULT one when the currency has none. */
    public BigDecimal amountFor(String mapPath, String currency) {
        final JsonElement map = get(mapPath);
        if (map != null && map.isJsonObject()) {
            final JsonObject amounts = map.getAsJsonObject();
            final String key = currency == null ? DEFAULT_KEY : currency.toUpperCase(Locale.ROOT);
            if (amounts.has(key) && !amounts.get(key).isJsonNull()) {
                return amounts.get(key).getAsBigDecimal();
            }
            if (amounts.has(DEFAULT_KEY) && !amounts.get(DEFAULT_KEY).isJsonNull()) {
                return amounts.get(DEFAULT_KEY).getAsBigDecimal();
            }
        }
        return null;
    }

    /**
     * The large cash threshold: the reporting threshold of the local currency (also the engine's structuring limit).
     */
    public BigDecimal largeCashThreshold(String localCurrency) {
        return amountFor(REPORTING_THRESHOLD, localCurrency);
    }

    public boolean largeCashAggregateDaily() {
        return flag("largeCash.aggregateDaily");
    }

    public String largeCashPeriod() {
        return text("largeCash.period");
    }

    public int largeCashDueWorkingDays() {
        return integer("largeCash.dueWorkingDays");
    }

    private static JsonObject startingJson() {
        final JsonObject root = new JsonObject();
        root.addProperty(SCHEMA_VERSION_KEY, SCHEMA_VERSION);
        for (Definition def : DEFINITIONS) {
            put(root, def.path(), toElement(def.start()));
        }
        for (MapDefinition map : MAPS) {
            final JsonObject values = new JsonObject();
            map.start().forEach((key, value) -> values.add(key, toElement(value)));
            put(root, map.path(), values);
        }
        return root;
    }

    private static JsonElement toElement(Object value) {
        if (value instanceof Boolean b) {
            return new JsonPrimitive(b);
        }
        if (value instanceof Number n) {
            return new JsonPrimitive(n);
        }
        if (value instanceof List<?> list) {
            final JsonArray array = new JsonArray();
            list.forEach(item -> array.add(String.valueOf(item)));
            return array;
        }
        return value == null ? JsonNull.INSTANCE : new JsonPrimitive(String.valueOf(value));
    }

    private static void put(JsonObject root, String path, JsonElement value) {
        final String[] parts = path.split("\\.");
        JsonObject current = root;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!current.has(parts[i]) || !current.get(parts[i]).isJsonObject()) {
                current.add(parts[i], new JsonObject());
            }
            current = current.getAsJsonObject(parts[i]);
        }
        current.add(parts[parts.length - 1], value);
    }

    /** Copies the changes into the target: objects are merged, a JSON null removes the key, anything else replaces. */
    static JsonObject merge(JsonObject target, JsonObject changes) {
        for (Map.Entry<String, JsonElement> entry : changes.entrySet()) {
            final String key = entry.getKey();
            final JsonElement value = entry.getValue();
            if (value == null || value.isJsonNull()) {
                target.remove(key);
            } else if (value.isJsonObject() && target.has(key) && target.get(key).isJsonObject()) {
                merge(target.getAsJsonObject(key), value.getAsJsonObject());
            } else {
                target.add(key, value.deepCopy());
            }
        }
        return target;
    }

    private static void flatten(String prefix, JsonObject object, Map<String, JsonElement> out) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            final String path = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (entry.getValue().isJsonObject()) {
                flatten(path, entry.getValue().getAsJsonObject(), out);
            } else {
                out.put(path, entry.getValue());
            }
        }
    }

    private static Object plain(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonObject()) {
            final Map<String, Object> map = new LinkedHashMap<>();
            element.getAsJsonObject().entrySet().forEach(e -> map.put(e.getKey(), plain(e.getValue())));
            return map;
        }
        if (element.isJsonArray()) {
            final List<Object> list = new ArrayList<>();
            element.getAsJsonArray().forEach(item -> list.add(plain(item)));
            return list;
        }
        final JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        if (primitive.isNumber()) {
            return new BigDecimal(primitive.getAsBigDecimal().stripTrailingZeros().toPlainString());
        }
        return primitive.getAsString();
    }

    public static boolean isEmailAddress(String value) {
        return EMAIL.matcher(value).matches();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FraudRuleSettings that && json.equals(that.json);
    }

    @Override
    public int hashCode() {
        return json.hashCode();
    }
}
