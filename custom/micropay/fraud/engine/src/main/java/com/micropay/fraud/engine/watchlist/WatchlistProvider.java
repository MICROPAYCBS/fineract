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

import java.io.IOException;

/**
 * A source of watchlist entries. The built-in providers read the OFAC, UN and EU lists and local CSV files; a paid
 * provider (World-Check, Dow Jones, LexisNexis and the like) plugs in by declaring another bean of this type.
 */
public interface WatchlistProvider {

    /**
     * Short, stable name of the list, for example {@code OFAC}. Used as the key of its entries and in alert reasons.
     */
    String source();

    /**
     * Fetches the whole current list.
     */
    WatchlistSnapshot fetch() throws IOException;
}
