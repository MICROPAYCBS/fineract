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

import java.time.Instant;

/**
 * When a list was last loaded and checked, and why the last check failed if it did.
 */
public record WatchlistSourceStatus(String source, String version, int entryCount, Instant loadedAt, Instant checkedAt, String lastError) {
}
