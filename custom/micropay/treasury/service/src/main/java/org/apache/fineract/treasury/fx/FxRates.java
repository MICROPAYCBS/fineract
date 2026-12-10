/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.fx;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Picking a rate: the latest on or before the date; on the same date BoU before manual before imported, then the latest
 * entered.
 */
public final class FxRates {

    private FxRates() {}

    /** A rate of a pair: units of the base currency for one unit of the quote currency. */
    public record Rate(Long id, LocalDate rateDate, FxRateType type, FxRateSource source, BigDecimal rate) {
    }

    public static Optional<Rate> latest(final List<Rate> rates, final FxRateType type, final LocalDate date) {
        return rates.stream().filter(r -> r.type() == type && !r.rateDate().isAfter(date))
                .max(Comparator.comparing(Rate::rateDate).thenComparing(Rate::source, Comparator.reverseOrder()).thenComparing(Rate::id));
    }

    /** Older than the maximum age in days on the date: refused for revaluation. */
    public static boolean isStale(final Rate rate, final LocalDate date, final int maxAgeDays) {
        return ChronoUnit.DAYS.between(rate.rateDate(), date) > maxAgeDays;
    }
}
