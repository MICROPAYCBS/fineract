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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/**
 * Working-day arithmetic for report due dates: Saturdays, Sundays and the given holidays are not working days.
 */
public final class FiaWorkingDays {

    private final Set<LocalDate> holidays;

    public FiaWorkingDays(Set<LocalDate> holidays) {
        this.holidays = holidays == null ? Set.of() : Set.copyOf(holidays);
    }

    public boolean isWorkingDay(LocalDate date) {
        final DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY && !holidays.contains(date);
    }

    /** The date that is {@code days} working days after {@code start} (start itself not counted). */
    public LocalDate plusWorkingDays(LocalDate start, int days) {
        LocalDate date = start;
        int counted = 0;
        while (counted < days) {
            date = date.plusDays(1);
            if (isWorkingDay(date)) {
                counted++;
            }
        }
        return date;
    }

    /**
     * Working days from {@code from} to {@code to}: positive when {@code to} is later (counting {@code to} if it is a
     * working day), zero on the same day, negative when {@code to} has passed.
     */
    public int workingDaysBetween(LocalDate from, LocalDate to) {
        if (from.equals(to)) {
            return 0;
        }
        final boolean forward = to.isAfter(from);
        LocalDate date = from;
        int count = 0;
        while (!date.equals(to)) {
            date = forward ? date.plusDays(1) : date.minusDays(1);
            final LocalDate counted = forward ? date : date.plusDays(1);
            if (isWorkingDay(counted)) {
                count++;
            }
        }
        return forward ? count : -count;
    }
}
