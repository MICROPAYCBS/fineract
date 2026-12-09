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

import java.time.LocalDate;

/**
 * Which core capital the net open position is measured against. The Foreign Exchange Business Rules 2010, r.6(1): the
 * daily open position lies within 25% of core capital "as at the preceding quarter".
 */
public enum NopCapitalBasis {

    /** The core capital in effect at the end of the calendar quarter before the as-of date (the default). */
    PRECEDING_QUARTER,
    /** The latest core capital in effect on the as-of date. */
    LATEST;

    /** The date whose core capital in effect applies to the date. */
    public LocalDate capitalDate(final LocalDate asOf) {
        return this == LATEST ? asOf : precedingQuarterEnd(asOf);
    }

    /**
     * The last day of the calendar quarter before the one the date falls in: 2026-10-16 and 2026-12-31 give 2026-09-30.
     */
    public static LocalDate precedingQuarterEnd(final LocalDate date) {
        final int firstMonth = (date.getMonthValue() - 1) / 3 * 3 + 1;
        return date.withDayOfMonth(1).withMonth(firstMonth).minusDays(1);
    }
}
