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

/**
 * One listed entry a subject matched, through its best-matching name.
 *
 * @param nameScore
 *            the name similarity alone, 0 to 100
 * @param score
 *            the name score adjusted for the date of birth check
 */
public record WatchlistMatch(WatchlistEntry entry, String matchedName, int nameScore, BirthDateCheck birthDateCheck, int score) {
}
