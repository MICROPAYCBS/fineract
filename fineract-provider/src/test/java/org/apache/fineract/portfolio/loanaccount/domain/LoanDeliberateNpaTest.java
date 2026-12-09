/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;

class LoanDeliberateNpaTest {

    @Test
    void markDeliberateNpaSetsFlagReasonAndNote() {
        final Loan loan = new Loan();
        final CodeValue reason = mock(CodeValue.class);
        final AppUser user = mock(AppUser.class);

        loan.markDeliberateNpa(reason, "Borrower fraud", user, LocalDate.of(2026, 10, 15));

        assertTrue(loan.isNpa());
        assertTrue(loan.isDeliberateNpa());
        assertEquals(reason, loan.getNpaReason());
        assertEquals("Borrower fraud", loan.getNpaReasonNote());
        assertEquals(LocalDate.of(2026, 10, 15), loan.getDeliberateNpaOnDate());
    }

    @Test
    void undoWhileStillOverdueKeepsNpaFlag() {
        final Loan loan = classifiedLoan();

        loan.undoDeliberateNpa(true);

        assertTrue(loan.isNpa());
        assertFalse(loan.isDeliberateNpa());
        assertNull(loan.getNpaReason());
        assertNull(loan.getNpaReasonNote());
        assertNull(loan.getDeliberateNpaOnDate());
    }

    @Test
    void undoBeforeOverdueThresholdClearsNpaFlag() {
        final Loan loan = classifiedLoan();

        loan.undoDeliberateNpa(false);

        assertFalse(loan.isNpa());
        assertFalse(loan.isDeliberateNpa());
        assertNull(loan.getNpaReasonNote());
    }

    private static Loan classifiedLoan() {
        final Loan loan = new Loan();
        loan.markDeliberateNpa(mock(CodeValue.class), "Court case", mock(AppUser.class), LocalDate.of(2026, 10, 1));
        return loan;
    }
}
