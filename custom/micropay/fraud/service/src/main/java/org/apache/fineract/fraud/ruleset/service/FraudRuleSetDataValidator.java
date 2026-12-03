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
package org.apache.fineract.fraud.ruleset.service;

import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.DESCRIPTION_MAX_LENGTH;
import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.DESCRIPTION_PARAM;
import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.EFFECTIVE_FROM_PARAM;
import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.REASON_MAX_LENGTH;
import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.REASON_PARAM;
import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.RESOURCE;
import static org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants.SETTINGS_PARAM;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings.Definition;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings.Kind;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings.MapDefinition;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.springframework.stereotype.Component;

/**
 * Validates the fraud rule set requests. Settings are checked whole (after the changes are applied): every fixed
 * setting present and within its bounds, currency and list names well formed, and the settings consistent with each
 * other (alert bands rising, auto-hold no lower than the alert threshold, and so on).
 */
@Component
@RequiredArgsConstructor
public class FraudRuleSetDataValidator {

    /** How far in the past an effective time may be (a clock a little behind); earlier ones are refused. */
    static final long PAST_GRACE_MINUTES = 5;

    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();
    private static final Set<String> SETTINGS_PARAMS = Set.of(SETTINGS_PARAM, DESCRIPTION_PARAM);
    private static final Set<String> APPROVE_PARAMS = Set.of(EFFECTIVE_FROM_PARAM);
    private static final Set<String> REASON_PARAMS = Set.of(REASON_PARAM);

    private final FromJsonHelper fromJsonHelper;

    public record SettingsValues(FraudRuleSettings settings, String description) {
    }

    /** The changes sent applied to {@code base}; a setting not sent keeps its value there. */
    public SettingsValues validateSettings(String json, FraudRuleSettings base, String currentDescription) {
        final JsonElement element = parse(json, SETTINGS_PARAMS);
        final JsonObject object = element.getAsJsonObject();
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        String description = currentDescription;
        if (object.has(DESCRIPTION_PARAM)) {
            description = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(DESCRIPTION_PARAM, element));
            validator.reset().parameter(DESCRIPTION_PARAM).value(description).ignoreIfNull().notExceedingLengthOf(DESCRIPTION_MAX_LENGTH);
        }
        FraudRuleSettings settings = base;
        if (object.has(SETTINGS_PARAM)) {
            final JsonElement sent = object.get(SETTINGS_PARAM);
            if (!sent.isJsonObject()) {
                validator.reset().parameter(SETTINGS_PARAM).failWithCodeAndMessage("not.an.object", "Settings must be an object");
            } else {
                settings = base.with(sent.getAsJsonObject());
                check(settings, validator);
            }
        }
        validator.throwValidationErrors();
        return new SettingsValues(settings, description);
    }

    /** @return the effective time (UTC): the one sent, or now when none is sent */
    public LocalDateTime validateApproval(String json, LocalDateTime now) {
        final JsonElement element = parse(StringUtils.isBlank(json) ? "{}" : json, APPROVE_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        final String value = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(EFFECTIVE_FROM_PARAM, element));
        LocalDateTime effective = now;
        if (value != null) {
            try {
                effective = OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime().withNano(0);
                if (effective.isBefore(now.minusMinutes(PAST_GRACE_MINUTES))) {
                    validator.reset().parameter(EFFECTIVE_FROM_PARAM).value(value).failWithCodeAndMessage("in.past",
                            "The effective time must not be in the past");
                } else if (effective.isBefore(now)) {
                    effective = now;
                }
            } catch (DateTimeParseException e) {
                validator.reset().parameter(EFFECTIVE_FROM_PARAM).value(value).failWithCodeAndMessage("invalid",
                        "The effective time must be an ISO date and time with its offset, such as 2026-12-31T00:00:00+03:00");
            }
        }
        validator.throwValidationErrors();
        return effective;
    }

    public String validateReason(String json) {
        final JsonElement element = parse(StringUtils.isBlank(json) ? "{}" : json, REASON_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        final String reason = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(REASON_PARAM, element));
        validator.reset().parameter(REASON_PARAM).value(reason).notBlank().notExceedingLengthOf(REASON_MAX_LENGTH);
        validator.throwValidationErrors();
        return reason;
    }

    /**
     * Adds an error for each setting that is unknown, of the wrong kind, out of bounds or inconsistent with another.
     */
    static void check(FraudRuleSettings settings, DataValidatorBuilder validator) {
        final Map<String, JsonElement> flat = settings.flatten();
        final Set<String> seen = new HashSet<>();
        for (Map.Entry<String, JsonElement> entry : flat.entrySet()) {
            final String path = entry.getKey();
            final JsonElement value = entry.getValue();
            if (FraudRuleSettings.SCHEMA_VERSION_KEY.equals(path)) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                        || value.getAsInt() != FraudRuleSettings.SCHEMA_VERSION) {
                    fail(validator, path, value, "unsupported.schema", "Settings layout " + value + " is not supported");
                }
                continue;
            }
            final Definition definition = FraudRuleSettings.definition(path);
            if (definition != null) {
                seen.add(path);
                checkValue(validator, path, value, definition.kind(), definition.min(), definition.max(), definition.choices());
                continue;
            }
            final MapDefinition map = FraudRuleSettings.mapDefinitionOf(path);
            final String key = map == null ? null : path.substring(map.path().length() + 1);
            if (map == null || key.contains(".")) {
                fail(validator, path, value, "unsupported", "Unknown setting " + path);
                continue;
            }
            if (!map.keys().matcher(key).matches()) {
                fail(validator, path, value, "invalid.key",
                        map.kind() == Kind.DECIMAL ? key + " is not a currency code (such as UGX) or DEFAULT"
                                : key + " is not a list name (capital letters, digits and underscores)");
                continue;
            }
            if (map.kind() == Kind.DECIMAL) {
                checkValue(validator, path, value, Kind.DECIMAL, null, FraudRuleSettings.MAX_AMOUNT, List.of());
                if (isNumber(value) && value.getAsBigDecimal().signum() <= 0) {
                    fail(validator, path, value, "not.positive", path + " must be more than 0");
                }
            } else {
                checkValue(validator, path, value, map.kind(), null, null, List.of());
            }
        }
        for (Definition definition : FraudRuleSettings.DEFINITIONS) {
            if (!seen.contains(definition.path())) {
                fail(validator, definition.path(), null, "required", definition.path() + " is required");
            }
        }
        for (MapDefinition map : FraudRuleSettings.MAPS) {
            if (map.defaultRequired() && !flat.containsKey(map.path() + "." + FraudRuleSettings.DEFAULT_KEY)) {
                fail(validator, map.path() + "." + FraudRuleSettings.DEFAULT_KEY, null, "required",
                        map.path() + " needs a DEFAULT amount for currencies not listed");
            }
        }
        if (validator.hasError()) {
            return;
        }
        consistency(settings, validator);
    }

    private static void consistency(FraudRuleSettings s, DataValidatorBuilder validator) {
        final int threshold = s.integer("alerts.threshold");
        final int medium = s.integer("alerts.mediumFrom");
        final int high = s.integer("alerts.highFrom");
        if (medium < threshold) {
            fail(validator, "alerts.mediumFrom", medium, "below.threshold", "The MEDIUM band must not start below the alert threshold");
        }
        if (high <= medium) {
            fail(validator, "alerts.highFrom", high, "not.above.medium", "The HIGH band must start above the MEDIUM band");
        }
        if (s.integer("autoHold.minScore") < threshold) {
            fail(validator, "autoHold.minScore", s.integer("autoHold.minScore"), "below.threshold",
                    "Auto-hold must not start below the alert threshold");
        }
        if (s.integer("watchlist.autoHold.minScore") < s.integer("watchlist.matchThreshold")) {
            fail(validator, "watchlist.autoHold.minScore", s.integer("watchlist.autoHold.minScore"), "below.match.threshold",
                    "Watchlist auto-hold must not start below the match threshold");
        }
        if (s.integer("rules.VELOCITY_HOUR.count") > s.integer("rules.VELOCITY_DAY.count")) {
            fail(validator, "rules.VELOCITY_HOUR.count", s.integer("rules.VELOCITY_HOUR.count"), "above.day",
                    "The count within an hour must not be more than the count within 24 hours");
        }
        if (s.integer("rules.ODD_HOURS.fromHour") == s.integer("rules.ODD_HOURS.toHour") % 24) {
            fail(validator, "rules.ODD_HOURS.toHour", s.integer("rules.ODD_HOURS.toHour"), "empty.window",
                    "The odd hours must start and end at different hours");
        }
        final boolean anyRule = FraudRuleSettings.RULES.stream().anyMatch(code -> s.flag("rules." + code + ".enabled"));
        if (!anyRule && !s.flag("anomaly.enabled")) {
            fail(validator, "rules", null, "all.off", "At least one rule or the anomaly model must stay on");
        }
        final JsonElement to = s.get(FraudRuleSettings.NOTIFY_TO);
        if (s.flag("notifications.enabled") && (to == null || !to.isJsonArray() || to.getAsJsonArray().isEmpty())) {
            fail(validator, FraudRuleSettings.NOTIFY_TO, null, "required", "Alert emails need at least one recipient");
        }
    }

    private static void checkValue(DataValidatorBuilder validator, String path, JsonElement value, Kind kind, BigDecimal min,
            BigDecimal max, List<String> choices) {
        switch (kind) {
            case BOOLEAN -> {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
                    fail(validator, path, value, "not.a.boolean", path + " must be true or false");
                }
            }
            case CHOICE -> {
                if (!value.isJsonPrimitive() || !choices.contains(value.getAsString())) {
                    fail(validator, path, value, "invalid", path + " must be one of " + String.join(", ", choices));
                }
            }
            case EMAILS -> checkEmails(validator, path, value);
            case INTEGER, DECIMAL -> {
                if (!isNumber(value)) {
                    fail(validator, path, value, "not.a.number", path + " must be a number");
                    return;
                }
                final BigDecimal number = value.getAsBigDecimal();
                if (kind == Kind.INTEGER && number.stripTrailingZeros().scale() > 0) {
                    fail(validator, path, value, "not.a.whole.number", path + " must be a whole number");
                } else if ((min != null && number.compareTo(min) < 0) || (max != null && number.compareTo(max) > 0)) {
                    fail(validator, path, value, "out.of.range", min == null ? path + " must not be more than " + max.toPlainString()
                            : path + " must be between " + min.toPlainString() + " and " + max.toPlainString());
                }
            }
        }
    }

    private static void checkEmails(DataValidatorBuilder validator, String path, JsonElement value) {
        if (!value.isJsonArray()) {
            fail(validator, path, value, "not.a.list", path + " must be a list of email addresses");
            return;
        }
        final JsonArray list = value.getAsJsonArray();
        if (list.size() > FraudRuleSettings.MAX_RECIPIENTS) {
            fail(validator, path, list.size(), "too.many", "At most " + FraudRuleSettings.MAX_RECIPIENTS + " recipients");
        }
        final Set<String> unique = new HashSet<>();
        for (JsonElement item : list) {
            final String address = item.isJsonPrimitive() ? item.getAsString().trim() : "";
            if (!FraudRuleSettings.isEmailAddress(address)) {
                fail(validator, path, address, "invalid.email", address + " is not an email address");
            } else if (!unique.add(address.toLowerCase(java.util.Locale.ROOT))) {
                fail(validator, path, address, "duplicate", address + " is listed twice");
            }
        }
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static void fail(DataValidatorBuilder validator, String path, Object value, String code, String message) {
        final Object shown = value instanceof JsonElement json ? (json.isJsonPrimitive() ? json.getAsString() : json.toString()) : value;
        validator.reset().parameter(SETTINGS_PARAM + "." + path).value(shown).failWithCodeAndMessage(code, message);
    }

    private JsonElement parse(String json, Set<String> supported) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        fromJsonHelper.checkForUnsupportedParameters(MAP_TYPE, json, supported);
        final JsonElement element = fromJsonHelper.parse(json);
        if (element == null || !element.isJsonObject()) {
            throw new InvalidJsonException();
        }
        return element;
    }
}
