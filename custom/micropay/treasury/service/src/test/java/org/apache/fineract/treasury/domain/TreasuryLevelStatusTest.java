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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TreasuryLevelStatusTest {

    private static final BigDecimal MIN = new BigDecimal("1000");
    private static final BigDecimal MAX = new BigDecimal("5000");

    @Test
    void balanceWithinLevelsIsOk() {
        assertEquals(TreasuryLevelStatus.OK, TreasuryLevelStatus.of(new BigDecimal("2500"), MIN, MAX));
    }

    @Test
    void boundsAreInclusive() {
        assertEquals(TreasuryLevelStatus.OK, TreasuryLevelStatus.of(new BigDecimal("1000.000000"), MIN, MAX));
        assertEquals(TreasuryLevelStatus.OK, TreasuryLevelStatus.of(new BigDecimal("5000"), MIN, MAX));
    }

    @Test
    void balanceUnderMinimumIsBelowMin() {
        assertEquals(TreasuryLevelStatus.BELOW_MIN, TreasuryLevelStatus.of(new BigDecimal("999.999999"), MIN, MAX));
    }

    @Test
    void balanceOverMaximumIsAboveMax() {
        assertEquals(TreasuryLevelStatus.ABOVE_MAX, TreasuryLevelStatus.of(new BigDecimal("5000.000001"), MIN, MAX));
    }

    @Test
    void missingBoundsAreNotChecked() {
        assertEquals(TreasuryLevelStatus.OK, TreasuryLevelStatus.of(new BigDecimal("-10"), null, null));
        assertEquals(TreasuryLevelStatus.OK, TreasuryLevelStatus.of(new BigDecimal("1000000"), MIN, null));
        assertEquals(TreasuryLevelStatus.BELOW_MIN, TreasuryLevelStatus.of(new BigDecimal("-10"), BigDecimal.ZERO, null));
        assertEquals(TreasuryLevelStatus.ABOVE_MAX, TreasuryLevelStatus.of(new BigDecimal("6000"), null, MAX));
    }

    @Test
    void missingBalanceCountsAsZero() {
        assertEquals(TreasuryLevelStatus.BELOW_MIN, TreasuryLevelStatus.of(null, MIN, MAX));
        assertEquals(TreasuryLevelStatus.OK, TreasuryLevelStatus.of(null, null, MAX));
    }

    @Test
    void onlyOkIsNotABreach() {
        assertFalse(TreasuryLevelStatus.OK.isBreach());
        assertTrue(TreasuryLevelStatus.BELOW_MIN.isBreach());
        assertTrue(TreasuryLevelStatus.ABOVE_MAX.isBreach());
    }
}
