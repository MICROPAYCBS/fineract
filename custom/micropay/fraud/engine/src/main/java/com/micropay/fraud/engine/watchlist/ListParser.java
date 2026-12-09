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
import java.io.InputStream;
import java.util.List;

/**
 * Reads one published list format.
 */
@FunctionalInterface
public interface ListParser {

    List<WatchlistEntry> parse(String source, InputStream in) throws IOException;
}
