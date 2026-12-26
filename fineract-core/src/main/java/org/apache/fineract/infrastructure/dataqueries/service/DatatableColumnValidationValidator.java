/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.dataqueries.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;

public final class DatatableColumnValidationValidator {

    private DatatableColumnValidationValidator() {}

    public static void validateStringValue(final ResultsetColumnHeaderData columnHeader, final String rawValue) {
        if (columnHeader == null || StringUtils.isBlank(rawValue)) {
            return;
        }
        if (!columnHeader.isStringDisplayType() && !columnHeader.isTextDisplayType()) {
            return;
        }

        final String value = rawValue.trim();
        if (columnHeader.getColumnLength() != null && columnHeader.getColumnLength() > 0
                && value.length() > columnHeader.getColumnLength()) {
            throw validationException(columnHeader.getColumnName(), "validation.msg.datatable.column.exceeds.max.length",
                    "Value exceeds maximum length of " + columnHeader.getColumnLength(), columnHeader.getColumnLength());
        }

        final String regex = columnHeader.getValidationRegex();
        if (StringUtils.isBlank(regex)) {
            return;
        }

        try {
            if (!Pattern.compile(regex).matcher(value).matches()) {
                final String message = StringUtils.defaultIfBlank(columnHeader.getValidationMessage(),
                        "Value does not match the required format");
                throw validationException(columnHeader.getColumnName(), "validation.msg.datatable.column.invalid.format", message, regex);
            }
        } catch (final PatternSyntaxException e) {
            throw validationException(columnHeader.getColumnName(), "validation.msg.datatable.column.invalid.regex.config",
                    "Column validation regex is invalid", regex, e);
        }
    }

    private static PlatformApiDataValidationException validationException(final String columnName, final String globalisationCode,
            final String defaultUserMessage, final Object limit) {
        return validationException(columnName, globalisationCode, defaultUserMessage, limit, null);
    }

    private static PlatformApiDataValidationException validationException(final String columnName, final String globalisationCode,
            final String defaultUserMessage, final Object limit, final Throwable cause) {
        final List<ApiParameterError> errors = new ArrayList<>();
        // limit is declared Object, so this binds to parameterError(code, message, parameterName, Object... args)
        errors.add(ApiParameterError.parameterError(globalisationCode, defaultUserMessage, columnName, limit));
        return new PlatformApiDataValidationException(errors, cause);
    }
}
