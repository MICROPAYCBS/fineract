/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.API_KEY_MAX_LENGTH;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.API_KEY_PARAM;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.BASE_URL_MAX_LENGTH;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.BASE_URL_PARAM;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.RESOURCE;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.springframework.stereotype.Component;

/**
 * Validates PUT /fraud/engine/connection. The values are never put into the errors: the key must not appear in a
 * response or a log.
 */
@Component
@RequiredArgsConstructor
public class FraudEngineConnectionValidator {

    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();
    private static final Set<String> SUPPORTED = Set.of(BASE_URL_PARAM, API_KEY_PARAM);

    private final FromJsonHelper fromJsonHelper;

    /**
     * What to change. A null field was not sent and is kept; "" clears it.
     *
     * @param baseUrl
     *            normalized (trimmed, trailing slashes removed)
     * @param apiKey
     *            trimmed
     */
    public record Update(String baseUrl, String apiKey) {

        @Override
        public String toString() {
            return "Update[baseUrl=" + baseUrl + ", apiKey=" + (apiKey == null ? "not sent" : "***") + "]";
        }
    }

    public Update validate(String json) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        fromJsonHelper.checkForUnsupportedParameters(MAP_TYPE, json, SUPPORTED);
        final JsonElement element = fromJsonHelper.parse(json);
        if (element == null || !element.isJsonObject()) {
            throw new InvalidJsonException();
        }
        final JsonObject object = element.getAsJsonObject();
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        if (!object.has(BASE_URL_PARAM) && !object.has(API_KEY_PARAM)) {
            validator.reset().failWithCodeNoParameterAddedToErrorCode("no.parameters.for.update");
            validator.throwValidationErrors();
        }

        String baseUrl = null;
        if (object.has(BASE_URL_PARAM)) {
            final String sent = string(object.get(BASE_URL_PARAM));
            if (sent == null) {
                validator.reset().parameter(BASE_URL_PARAM).failWithCodeAndMessage("invalid", "The address must be text");
            } else if (sent.trim().length() > BASE_URL_MAX_LENGTH) {
                validator.reset().parameter(BASE_URL_PARAM).failWithCodeAndMessage("too.long",
                        "The address must be at most " + BASE_URL_MAX_LENGTH + " characters", BASE_URL_MAX_LENGTH);
            } else {
                baseUrl = FraudEngineUrls.normalize(sent);
                if (!baseUrl.isEmpty() && !FraudEngineUrls.isValid(baseUrl)) {
                    validator.reset().parameter(BASE_URL_PARAM).failWithCodeAndMessage("invalid",
                            "The address must be a full http:// or https:// address without a user name, query or fragment");
                }
            }
        }

        String apiKey = null;
        if (object.has(API_KEY_PARAM)) {
            final String sent = string(object.get(API_KEY_PARAM));
            if (sent == null) {
                validator.reset().parameter(API_KEY_PARAM).failWithCodeAndMessage("invalid", "The key must be text");
            } else {
                apiKey = sent.trim();
                if (apiKey.length() > API_KEY_MAX_LENGTH) {
                    validator.reset().parameter(API_KEY_PARAM).failWithCodeAndMessage("too.long",
                            "The key must be at most " + API_KEY_MAX_LENGTH + " characters", API_KEY_MAX_LENGTH);
                }
            }
        }
        validator.throwValidationErrors();
        return new Update(baseUrl, apiKey);
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }
}
