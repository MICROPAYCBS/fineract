/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.junit.jupiter.api.Test;

/**
 * Verifies savings product validity date ordering matches loan product rules: closeDate must not be before startDate.
 */
class SavingsProductDateExceptionTest {

    @Test
    void closeDateBeforeStartDate_isRejected() {
        final LocalDate startDate = LocalDate.of(2024, 12, 31);
        final LocalDate closeDate = LocalDate.of(2024, 1, 1);

        final SavingsProductDateException exception = assertThrows(SavingsProductDateException.class,
                () -> validateInputDates(startDate, closeDate));
        assertEquals("error.msg.savings.product.close.date.cannot.be.before.start.date", exception.getGlobalisationMessageCode());
    }

    @Test
    void closeDateOnOrAfterStartDate_isAllowed() {
        validateInputDates(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31));
        validateInputDates(LocalDate.of(2024, 6, 15), LocalDate.of(2024, 6, 15));
    }

    @Test
    void nullDates_areAllowed() {
        validateInputDates(null, null);
        validateInputDates(LocalDate.of(2024, 1, 1), null);
        validateInputDates(null, LocalDate.of(2024, 12, 31));
    }

    private void validateInputDates(final LocalDate startDate, final LocalDate closeDate) {
        if (closeDate != null && DateUtils.isBefore(closeDate, startDate)) {
            throw new SavingsProductDateException(startDate == null ? null : startDate.toString(), closeDate.toString());
        }
    }
}
