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
package org.apache.fineract.fraud.riskscore.service;

import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.CLIENT_ID_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.CONFIRMED_ALERTS_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.CONFIRMED_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.COUNTRY_RESOURCE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.DATE_FORMAT_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.DESCRIPTION_MAX_LENGTH;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.DESCRIPTION_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.EXPIRY_DATE_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.LIST_DATE_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.LOCALE_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.NOTES_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.NOTE_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.OPEN_ALERTS_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.OPEN_WATCHLIST_MATCHES_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.OVERRIDE_RESOURCE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.REASON_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.RESOURCE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.RISK_LEVEL_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SETTINGS_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SETTINGS_RESOURCE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SIGNAL_RESOURCE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SOURCE_MAX_LENGTH;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SOURCE_PARAM;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.TEXT_MAX_LENGTH;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.TIER_PARAM;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskSignals;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.springframework.stereotype.Component;

/**
 * Validates the risk scoring requests.
 */
@Component
@RequiredArgsConstructor
public class RiskScoreDataValidator {

    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();
    private static final Set<String> OVERRIDE_PARAMS = Set.of(TIER_PARAM, REASON_PARAM, EXPIRY_DATE_PARAM, DATE_FORMAT_PARAM, LOCALE_PARAM);
    private static final Set<String> NOTE_PARAMS = Set.of(NOTE_PARAM);
    private static final Set<String> SETTINGS_PARAMS = Set.of(SETTINGS_PARAM, DESCRIPTION_PARAM);
    private static final Set<String> COUNTRY_PARAMS = Set.of(RISK_LEVEL_PARAM, SOURCE_PARAM, LIST_DATE_PARAM, CONFIRMED_PARAM, NOTES_PARAM,
            DATE_FORMAT_PARAM, LOCALE_PARAM);
    private static final Set<String> SIGNAL_PARAMS = Set.of(CLIENT_ID_PARAM, OPEN_ALERTS_PARAM, CONFIRMED_ALERTS_PARAM,
            OPEN_WATCHLIST_MATCHES_PARAM);

    private final FromJsonHelper fromJsonHelper;

    public record OverrideValues(RiskTier tier, String reason, LocalDate expiryDate) {
    }

    public record SettingsValues(RiskScoreSettings settings, String description) {
    }

    public record CountryValues(RiskLevel level, String source, LocalDate listDate, boolean confirmed, String notes) {
    }

    public record SignalValues(Long clientId, RiskSignals signals) {
    }

    public OverrideValues validateOverride(String json, LocalDate today) {
        final JsonElement element = parse(json, OVERRIDE_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(OVERRIDE_RESOURCE);
        final String tierValue = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(TIER_PARAM, element));
        validator.reset().parameter(TIER_PARAM).value(tierValue).notBlank();
        final RiskTier tier = RiskTier.parse(tierValue).orElse(null);
        if (tierValue != null && tier == null) {
            validator.reset().parameter(TIER_PARAM).value(tierValue).failWithCodeAndMessage("invalid",
                    "Tier must be LOW, MEDIUM, HIGH or VERY_HIGH");
        }
        final String reason = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(REASON_PARAM, element));
        validator.reset().parameter(REASON_PARAM).value(reason).notBlank().notExceedingLengthOf(TEXT_MAX_LENGTH);
        final LocalDate expiry = element.getAsJsonObject().has(EXPIRY_DATE_PARAM)
                ? fromJsonHelper.extractLocalDateNamed(EXPIRY_DATE_PARAM, element)
                : null;
        if (expiry != null && !expiry.isAfter(today)) {
            validator.reset().parameter(EXPIRY_DATE_PARAM).value(expiry).failWithCodeAndMessage("not.in.future",
                    "Expiry date must be after today");
        }
        validator.throwValidationErrors();
        return new OverrideValues(tier, reason, expiry);
    }

    /** An optional note of at most 500 characters. */
    public String validateNote(String json, String resource, boolean required) {
        final JsonElement element = parse(StringUtils.isBlank(json) ? "{}" : json, NOTE_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(resource);
        final String note = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTE_PARAM, element));
        if (required) {
            validator.reset().parameter(NOTE_PARAM).value(note).notBlank();
        }
        validator.reset().parameter(NOTE_PARAM).value(note).ignoreIfNull().notExceedingLengthOf(TEXT_MAX_LENGTH);
        validator.throwValidationErrors();
        return note;
    }

    public String validateReviewNote(String json) {
        return validateNote(json, RESOURCE, false);
    }

    /**
     * The settings sent replace those of {@code base}; a key not sent keeps its value there.
     */
    public SettingsValues validateSettings(String json, RiskScoreSettings base, String currentDescription) {
        final JsonElement element = parse(json, SETTINGS_PARAMS);
        final JsonObject object = element.getAsJsonObject();
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(SETTINGS_RESOURCE);
        String description = currentDescription;
        if (object.has(DESCRIPTION_PARAM)) {
            description = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(DESCRIPTION_PARAM, element));
            validator.reset().parameter(DESCRIPTION_PARAM).value(description).ignoreIfNull().notExceedingLengthOf(DESCRIPTION_MAX_LENGTH);
        }
        RiskScoreSettings settings = base;
        if (object.has(SETTINGS_PARAM)) {
            final JsonElement sent = object.get(SETTINGS_PARAM);
            if (!sent.isJsonObject()) {
                validator.reset().parameter(SETTINGS_PARAM).failWithCodeAndMessage("not.an.object", "Settings must be an object");
            } else {
                final JsonObject values = sent.getAsJsonObject();
                for (String key : values.keySet()) {
                    final JsonElement value = values.get(key);
                    if (RiskScoreSettings.VERY_HIGH_ON_HARD_TRIGGER.equals(key)) {
                        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
                            validator.reset().parameter(SETTINGS_PARAM + "." + key).failWithCodeAndMessage("not.a.boolean",
                                    key + " must be true or false");
                        }
                        continue;
                    }
                    final int[] bounds = RiskScoreSettings.INT_BOUNDS.get(key);
                    if (bounds == null) {
                        validator.reset().parameter(SETTINGS_PARAM + "." + key).failWithCodeAndMessage("unsupported",
                                "Unknown setting " + key);
                        continue;
                    }
                    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                            || value.getAsDouble() != Math.rint(value.getAsDouble())) {
                        validator.reset().parameter(SETTINGS_PARAM + "." + key).failWithCodeAndMessage("not.a.whole.number",
                                key + " must be a whole number");
                        continue;
                    }
                    final int number = value.getAsInt();
                    if (number < bounds[0] || number > bounds[1]) {
                        validator.reset().parameter(SETTINGS_PARAM + "." + key).value(number).failWithCodeAndMessage("out.of.range",
                                key + " must be between " + bounds[0] + " and " + bounds[1]);
                    }
                }
                if (errors.isEmpty()) {
                    settings = RiskScoreSettings.fromMap(values, base.toMap());
                    if (settings.mediumFrom() >= settings.highFrom()) {
                        validator.reset().parameter(SETTINGS_PARAM + ".mediumFrom").value(settings.mediumFrom())
                                .failWithCodeAndMessage("not.below.high", "The MEDIUM band must start below the HIGH band");
                    }
                }
            }
        }
        validator.throwValidationErrors();
        return new SettingsValues(settings, description);
    }

    public CountryValues validateCountry(String json) {
        final JsonElement element = parse(json, COUNTRY_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(COUNTRY_RESOURCE);
        final String levelValue = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(RISK_LEVEL_PARAM, element));
        validator.reset().parameter(RISK_LEVEL_PARAM).value(levelValue).notBlank()
                .isOneOfTheseStringValues(List.of("NONE", "LOW", "MEDIUM", "HIGH"));
        final String source = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(SOURCE_PARAM, element));
        validator.reset().parameter(SOURCE_PARAM).value(source).ignoreIfNull().notExceedingLengthOf(SOURCE_MAX_LENGTH);
        final LocalDate listDate = element.getAsJsonObject().has(LIST_DATE_PARAM)
                ? fromJsonHelper.extractLocalDateNamed(LIST_DATE_PARAM, element)
                : null;
        final boolean confirmed = Boolean.TRUE.equals(fromJsonHelper.extractBooleanNamed(CONFIRMED_PARAM, element));
        final String notes = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTES_PARAM, element));
        validator.reset().parameter(NOTES_PARAM).value(notes).ignoreIfNull().notExceedingLengthOf(TEXT_MAX_LENGTH);
        validator.throwValidationErrors();
        return new CountryValues(levelValue == null ? RiskLevel.NONE : RiskLevel.valueOf(levelValue), source, listDate, confirmed, notes);
    }

    public SignalValues validateSignals(String json) {
        final JsonElement element = parse(json, SIGNAL_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(SIGNAL_RESOURCE);
        final Long clientId = fromJsonHelper.extractLongNamed(CLIENT_ID_PARAM, element);
        validator.reset().parameter(CLIENT_ID_PARAM).value(clientId).notNull().longGreaterThanZero();
        final Integer open = fromJsonHelper.extractIntegerSansLocaleNamed(OPEN_ALERTS_PARAM, element);
        final Integer confirmed = fromJsonHelper.extractIntegerSansLocaleNamed(CONFIRMED_ALERTS_PARAM, element);
        final Integer watchlist = fromJsonHelper.extractIntegerSansLocaleNamed(OPEN_WATCHLIST_MATCHES_PARAM, element);
        validator.reset().parameter(OPEN_ALERTS_PARAM).value(open).notNull().integerZeroOrGreater();
        validator.reset().parameter(CONFIRMED_ALERTS_PARAM).value(confirmed).notNull().integerZeroOrGreater();
        validator.reset().parameter(OPEN_WATCHLIST_MATCHES_PARAM).value(watchlist).notNull().integerZeroOrGreater();
        validator.throwValidationErrors();
        return new SignalValues(clientId, new RiskSignals(open, confirmed, watchlist));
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
