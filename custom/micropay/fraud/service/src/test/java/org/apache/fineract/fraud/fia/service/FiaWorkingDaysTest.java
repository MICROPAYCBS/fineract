/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FiaWorkingDaysTest {

    // 2026-12-04 is a Friday
    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 4);

    @Test
    void twoWorkingDaysAfterAFridayIsTuesday() {
        assertEquals(LocalDate.of(2026, 12, 8), new FiaWorkingDays(Set.of()).plusWorkingDays(FRIDAY, 2));
    }

    @Test
    void holidaysAreSkipped() {
        // Monday 7 December a holiday: Friday + 2 working days is Wednesday
        final FiaWorkingDays days = new FiaWorkingDays(Set.of(LocalDate.of(2026, 12, 7)));
        assertEquals(LocalDate.of(2026, 12, 9), days.plusWorkingDays(FRIDAY, 2));
    }

    @Test
    void aSuspicionFormedOnASaturdayCountsFromMonday() {
        assertEquals(LocalDate.of(2026, 12, 8), new FiaWorkingDays(Set.of()).plusWorkingDays(LocalDate.of(2026, 12, 5), 2));
    }

    @Test
    void workingDaysLeftAndOverdue() {
        final FiaWorkingDays days = new FiaWorkingDays(Set.of());
        final LocalDate tuesday = LocalDate.of(2026, 12, 8);
        assertEquals(2, days.workingDaysBetween(FRIDAY, tuesday));
        assertEquals(0, days.workingDaysBetween(tuesday, tuesday));
        assertEquals(-1, days.workingDaysBetween(LocalDate.of(2026, 12, 9), tuesday));
        assertEquals(-2, days.workingDaysBetween(LocalDate.of(2026, 12, 10), tuesday));
    }
}
