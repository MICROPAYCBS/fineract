/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.watchlist;

import java.time.LocalDate;
import java.util.List;

/**
 * How a client's date of birth compares with a listed person's.
 */
public enum BirthDateCheck {

    /** The same full date, or the same year when the list only gives a year. */
    MATCH,
    /** Within a year of a listed date; lists often only know an approximate year. */
    CLOSE,
    /** More than a year away from every listed date: most likely a different person with a similar name. */
    MISMATCH,
    /** Either side has no date of birth. */
    UNKNOWN;

    /** Score points added for a matching full date of birth. */
    static final int MATCH_BONUS = 5;
    /** Score points taken off when the dates of birth clearly differ. */
    static final int MISMATCH_PENALTY = 25;

    public static BirthDateCheck of(LocalDate dateOfBirth, List<String> listed) {
        if (dateOfBirth == null || listed.isEmpty()) {
            return UNKNOWN;
        }
        boolean close = false;
        for (String date : listed) {
            final int year = BirthDates.year(date);
            if (date.length() == 4 ? year == dateOfBirth.getYear() : date.equals(dateOfBirth.toString())) {
                return MATCH;
            }
            if (Math.abs(year - dateOfBirth.getYear()) <= 1) {
                close = true;
            }
        }
        return close ? CLOSE : MISMATCH;
    }

    public int adjust(int nameScore) {
        return switch (this) {
            case MATCH -> Math.min(100, nameScore + MATCH_BONUS);
            case MISMATCH -> Math.max(0, nameScore - MISMATCH_PENALTY);
            default -> nameScore;
        };
    }
}
