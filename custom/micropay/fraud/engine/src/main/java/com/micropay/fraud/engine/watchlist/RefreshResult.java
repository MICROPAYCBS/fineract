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
 * What happened to one list in a refresh.
 */
public record RefreshResult(String source, Outcome outcome, int entries, String message) {

    public enum Outcome {
        /** A new version was stored. */
        LOADED,
        /** The published list is the one already stored. */
        UNCHANGED,
        /** The download or parse failed, or the list looked broken; the stored copy stays in use. */
        FAILED
    }
}
