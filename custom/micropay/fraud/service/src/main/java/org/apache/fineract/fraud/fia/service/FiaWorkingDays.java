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
