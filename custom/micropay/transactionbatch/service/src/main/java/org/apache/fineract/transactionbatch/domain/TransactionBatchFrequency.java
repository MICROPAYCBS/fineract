/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.domain;

import java.time.LocalDate;
import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TransactionBatchFrequency {

    DAYS(0, "DAYS"), //
    WEEKS(1, "WEEKS"), //
    MONTHS(2, "MONTHS"), //
    YEARS(3, "YEARS");

    private final Integer value;
    private final String code;

    public LocalDate plus(final LocalDate date, final int number) {
        return switch (this) {
            case DAYS -> date.plusDays(number);
            case WEEKS -> date.plusWeeks(number);
            case MONTHS -> date.plusMonths(number);
            case YEARS -> date.plusYears(number);
        };
    }

    public static TransactionBatchFrequency fromInt(final Integer value) {
        return Arrays.stream(values()).filter(unit -> unit.value.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown frequency " + value));
    }

    public static TransactionBatchFrequency fromCode(final String code) {
        return Arrays.stream(values()).filter(unit -> unit.code.equalsIgnoreCase(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown frequency " + code));
    }
}
