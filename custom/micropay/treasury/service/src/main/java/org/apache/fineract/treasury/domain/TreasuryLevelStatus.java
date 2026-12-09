/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

import java.math.BigDecimal;

/**
 * A balance against the minimum and maximum set on its treasury account. Both bounds are inclusive and either may be
 * left out.
 */
public enum TreasuryLevelStatus {

    OK, //
    BELOW_MIN, //
    ABOVE_MAX; //

    public static TreasuryLevelStatus of(final BigDecimal balance, final BigDecimal minBalance, final BigDecimal maxBalance) {
        final BigDecimal value = balance == null ? BigDecimal.ZERO : balance;
        if (minBalance != null && value.compareTo(minBalance) < 0) {
            return BELOW_MIN;
        }
        if (maxBalance != null && value.compareTo(maxBalance) > 0) {
            return ABOVE_MAX;
        }
        return OK;
    }

    public boolean isBreach() {
        return this != OK;
    }
}
