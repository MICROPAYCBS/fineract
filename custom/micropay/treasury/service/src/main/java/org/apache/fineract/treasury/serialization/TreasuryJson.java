/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.serialization;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;

/**
 * Reads text and ids from a treasury request. A value of another shape (an object or a list where text is expected,
 * letters where an id is) is the caller's mistake and is refused as one, naming the parameter.
 */
final class TreasuryJson {

    private TreasuryJson() {}

    /** The text of the parameter as sent, or null when it is missing or null. */
    static String raw(final JsonObject object, final String parameterName) {
        return raw(object.get(parameterName), parameterName);
    }

    static String raw(final JsonElement value, final String parameterName) {
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive()) {
            throw invalid(parameterName, "not.text", value.toString(), null);
        }
        return value.getAsString();
    }

    /** The trimmed text of the parameter, or null when it is missing, null or blank. */
    static String text(final JsonObject object, final String parameterName) {
        return StringUtils.trimToNull(raw(object, parameterName));
    }

    /** The whole number of the parameter, or null when it is missing, null or blank. */
    static Long id(final JsonObject object, final String parameterName) {
        final String text = text(object, parameterName);
        if (text == null) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (final NumberFormatException e) {
            throw invalid(parameterName, "not.a.whole.number", text, e);
        }
    }

    private static PlatformApiDataValidationException invalid(final String parameterName, final String code, final String value,
            final Exception cause) {
        final List<ApiParameterError> errors = List
                .of(ApiParameterError.parameterErrorWithValue("validation.msg.treasury." + parameterName + "." + code,
                        "The parameter `" + parameterName + "` is not valid.", parameterName, value));
        return cause == null ? new PlatformApiDataValidationException(errors) : new PlatformApiDataValidationException(errors, cause);
    }
}
