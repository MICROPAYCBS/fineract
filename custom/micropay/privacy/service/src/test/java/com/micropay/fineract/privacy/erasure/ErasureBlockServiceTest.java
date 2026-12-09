/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.erasure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ErasureBlockServiceTest {

    @Test
    void retentionEndsYearsAfterClosure() {
        assertEquals(LocalDate.of(2036, 2, 28), ErasureBlockService.retentionEndsOn(LocalDate.of(2026, 2, 28), 10));
        assertEquals(LocalDate.of(2026, 12, 3), ErasureBlockService.retentionEndsOn(LocalDate.of(2026, 12, 3), 0));
        assertNull(ErasureBlockService.retentionEndsOn(null, 10));
    }

    @Test
    void retentionMessageGivesTheLegalReasonAndDate() {
        assertEquals(
                "The bank must keep a customer's records for 10 years after the relationship ends. The customer was closed on "
                        + "3 December 2026, so the data must be kept until 3 December 2036.",
                ErasureBlockService.retentionMessage(LocalDate.of(2026, 12, 3), 10, LocalDate.of(2036, 12, 3)));
        assertEquals("The customer has no closure date, so the retention period cannot be worked out.",
                ErasureBlockService.retentionMessage(null, 10, null));
        assertEquals("1 year", ErasureBlockService.plural(1, "year"));
    }

    @Test
    void readsDatesFromTheDatabaseTypes() {
        assertEquals(LocalDate.of(2026, 1, 5), ErasureBlockService.toLocalDate(Date.valueOf(LocalDate.of(2026, 1, 5))));
        assertEquals(LocalDate.of(2026, 1, 5), ErasureBlockService.toLocalDate(Timestamp.valueOf(LocalDateTime.of(2026, 1, 5, 23, 0))));
        assertEquals(LocalDate.of(2026, 1, 5), ErasureBlockService.toLocalDate("2026-01-05"));
        assertNull(ErasureBlockService.toLocalDate(null));
    }

    @Test
    void erasedName() {
        assertEquals("Erased client 42", ErasureConstants.erasedName(42L));
    }
}
