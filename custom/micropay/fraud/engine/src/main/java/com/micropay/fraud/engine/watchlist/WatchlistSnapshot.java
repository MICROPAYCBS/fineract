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

import java.util.List;

/**
 * A full copy of one list as published.
 *
 * @param version
 *            identifies the content, for example its SHA-256, so an unchanged list is not reloaded
 */
public record WatchlistSnapshot(String source, String version, List<WatchlistEntry> entries) {

    public WatchlistSnapshot {
        entries = List.copyOf(entries);
    }
}
