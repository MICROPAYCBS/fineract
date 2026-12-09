/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

/**
 * A ladder bucket: the days from {@code fromDay} to {@code toDay} after the as-of date, both included; {@code toDay}
 * null for the open-ended last bucket.
 */
public record Bucket(int seq, String code, String label, int fromDay, Integer toDay) {

    public boolean contains(final long day) {
        return day >= this.fromDay && (this.toDay == null || day <= this.toDay);
    }

    /** Calendar days the bucket spans; zero for an open-ended one. */
    public int days() {
        return this.toDay == null ? 0 : this.toDay - this.fromDay + 1;
    }
}
