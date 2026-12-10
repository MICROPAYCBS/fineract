/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.service;

import java.util.Locale;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.accountnumberformat.domain.CheckDigitAlgorithm;

public final class CheckDigitCalculator {

    private CheckDigitCalculator() {}

    public static String calculate(final CheckDigitAlgorithm algorithm, final String body) {
        if (algorithm == null || algorithm == CheckDigitAlgorithm.NONE) {
            return "0";
        }
        final String alphanumericBody = body.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
        final String numericBody = body.replaceAll("[^0-9]", "");
        return switch (algorithm) {
            case LUHN -> String.valueOf(luhnCheckDigit(numericBody));
            case MOD10 -> String.valueOf(mod10CheckDigit(alphanumericBody));
            case MOD11 -> String.valueOf(mod11CheckDigit(numericBody));
            default -> "0";
        };
    }

    private static int luhnCheckDigit(final String number) {
        int sum = 0;
        boolean alternate = true;
        for (int i = number.length() - 1; i >= 0; i--) {
            int n = Character.digit(number.charAt(i), 10);
            if (alternate) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            sum += n;
            alternate = !alternate;
        }
        return (10 - (sum % 10)) % 10;
    }

    private static int mod10CheckDigit(final String number) {
        int sum = 0;
        for (int i = 0; i < number.length(); i++) {
            sum += Character.digit(number.charAt(i), 36);
        }
        return sum % 10;
    }

    private static int mod11CheckDigit(final String number) {
        int sum = 0;
        int weight = 2;
        for (int i = number.length() - 1; i >= 0; i--) {
            sum += Character.digit(number.charAt(i), 10) * weight;
            weight = weight >= 7 ? 2 : weight + 1;
        }
        final int remainder = sum % 11;
        final int digit = 11 - remainder;
        return digit >= 10 ? 0 : digit;
    }

    public static String normalizeSegmentValue(final String rawValue, final int width, final boolean numericPadding) {
        if (StringUtils.isBlank(rawValue)) {
            return StringUtils.repeat("0", width);
        }
        String value = rawValue.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (value.length() > width) {
            value = value.substring(0, width);
        }
        if (numericPadding) {
            return StringUtils.leftPad(value, width, '0');
        }
        return StringUtils.rightPad(value, width, '0');
    }
}
