/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.data;

import java.math.BigDecimal;

/**
 * Amount and count caps for one direction. A null dimension is not limited.
 */
public record SavingsChannelLimitValues(BigDecimal maxPerTxn, BigDecimal maxPerDay, BigDecimal maxPerMonth, Integer maxCountPerDay,
        Integer maxCountPerMonth) {

    public static SavingsChannelLimitValues none() {
        return new SavingsChannelLimitValues(null, null, null, null, null);
    }

    public boolean isUnlimited() {
        return this.maxPerTxn == null && this.maxPerDay == null && this.maxPerMonth == null && this.maxCountPerDay == null
                && this.maxCountPerMonth == null;
    }
}
