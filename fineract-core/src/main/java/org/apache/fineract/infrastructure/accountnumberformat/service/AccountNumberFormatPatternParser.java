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

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;

public final class AccountNumberFormatPatternParser {

    private static final Pattern SEGMENT_PATTERN = Pattern.compile("\\{(\\w+):(\\d+)\\}");

    private AccountNumberFormatPatternParser() {}

    public static List<FormatSegment> parse(final String formatPattern) {
        final List<FormatSegment> segments = new ArrayList<>();
        final Matcher matcher = SEGMENT_PATTERN.matcher(formatPattern);
        while (matcher.find()) {
            segments.add(new FormatSegment(matcher.group(1), Integer.parseInt(matcher.group(2))));
        }
        return segments;
    }

    public static boolean requiresOfficeCode(final String formatPattern) {
        return formatPattern != null && formatPattern.contains("{officeCode:");
    }

    public static boolean containsSequenceSegment(final List<FormatSegment> segments) {
        return segments.stream().anyMatch(segment -> "sequence".equals(segment.getToken()));
    }

    public static boolean containsCheckDigitSegment(final List<FormatSegment> segments) {
        return segments.stream().anyMatch(segment -> "checkDigit".equals(segment.getToken()));
    }

    @Getter
    public static final class FormatSegment {

        private final String token;
        private final int width;

        public FormatSegment(final String token, final int width) {
            this.token = token;
            this.width = width;
        }

        public boolean isCheckDigit() {
            return "checkDigit".equals(this.token);
        }

        public boolean isSequence() {
            return "sequence".equals(this.token);
        }
    }
}
