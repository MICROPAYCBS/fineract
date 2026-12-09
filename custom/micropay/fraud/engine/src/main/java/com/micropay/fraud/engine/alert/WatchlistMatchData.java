/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.alert;

import java.util.List;

/**
 * One listed entry behind a watchlist alert.
 *
 * @param entryName
 *            the entry's primary name on the list
 * @param matchedName
 *            the listed name (primary or alias) that matched the client's name
 * @param birthDateCheck
 *            MATCH, CLOSE, MISMATCH or UNKNOWN
 */
public record WatchlistMatchData(String source, String entryUid, String entryName, String matchedName, String clientName, int score,
        String birthDateCheck, List<String> programs) {
}
