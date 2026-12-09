/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.stress;

/**
 * What a shock does.
 *
 * <ul>
 * <li>MULTIPLY: the matching lines at {@code factor} percent (collections at 60%, agent float demand at 150%).</li>
 * <li>ADD_OUTFLOW_PCT_OF_BALANCE: an extra outflow of {@code factor} percent of the balance of the matching lines
 * (their contractual total over every bucket) in the target bucket, the first by default (a 20% run on demand savings
 * in the first week).</li>
 * <li>REMOVE_ROLLOVER: the matching DEALS or TERM_DEPOSITS lines without their behavioural rollover.</li>
 * <li>HAIRCUT_LIQUID_ASSET: a further {@code factor} percent haircut on an asset class's counterbalancing
 * capacity.</li>
 * <li>FREEZE_LINE: funding lines of a source type, or one funding line, unavailable.</li>
 * </ul>
 */
public enum ShockType {

    MULTIPLY, //
    ADD_OUTFLOW_PCT_OF_BALANCE, //
    REMOVE_ROLLOVER, //
    HAIRCUT_LIQUID_ASSET, //
    FREEZE_LINE; //

    /** Changes ladder lines rather than the capacity. */
    public boolean shocksLines() {
        return this == MULTIPLY || this == ADD_OUTFLOW_PCT_OF_BALANCE || this == REMOVE_ROLLOVER;
    }
}
