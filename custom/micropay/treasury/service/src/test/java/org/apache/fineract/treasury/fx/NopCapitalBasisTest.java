/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NopCapitalBasisTest {

    @Test
    void theCapitalDateIsTheEndOfThePrecedingQuarter() {
        assertEquals(LocalDate.of(2026, 9, 30), NopCapitalBasis.PRECEDING_QUARTER.capitalDate(LocalDate.of(2026, 10, 16)));
        assertEquals(LocalDate.of(2026, 9, 30), NopCapitalBasis.PRECEDING_QUARTER.capitalDate(LocalDate.of(2026, 12, 31)));
        assertEquals(LocalDate.of(2026, 9, 30), NopCapitalBasis.PRECEDING_QUARTER.capitalDate(LocalDate.of(2026, 10, 1)));
        assertEquals(LocalDate.of(2026, 6, 30), NopCapitalBasis.PRECEDING_QUARTER.capitalDate(LocalDate.of(2026, 9, 30)),
                "a quarter end looks at the quarter before");
        assertEquals(LocalDate.of(2025, 12, 31), NopCapitalBasis.PRECEDING_QUARTER.capitalDate(LocalDate.of(2026, 2, 28)));
        assertEquals(LocalDate.of(2026, 10, 16), NopCapitalBasis.LATEST.capitalDate(LocalDate.of(2026, 10, 16)));
    }
}
