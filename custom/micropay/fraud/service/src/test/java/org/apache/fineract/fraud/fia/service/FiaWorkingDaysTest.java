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
