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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.junit.jupiter.api.Test;

class TreasuryWorkflowStatusTest {

    @Test
    void transferMovesForwardOneStepAtATime() {
        assertEquals(Set.of(TreasuryTransferStatus.REQUESTED), matching(TreasuryTransferStatus::canApprove));
        assertEquals(Set.of(TreasuryTransferStatus.APPROVED), matching(TreasuryTransferStatus::canSend));
        assertEquals(Set.of(TreasuryTransferStatus.SENT), matching(TreasuryTransferStatus::canReceive));
    }

    @Test
    void onlyUnsentTransfersCanBeCancelled() {
        assertEquals(Set.of(TreasuryTransferStatus.REQUESTED, TreasuryTransferStatus.APPROVED),
                matching(TreasuryTransferStatus::canCancel));
    }

    @Test
    void floatRequestMovesForwardOneStepAtATime() {
        assertTrue(TreasuryFloatRequestStatus.REQUESTED.canApprove());
        assertFalse(TreasuryFloatRequestStatus.REQUESTED.canExecute());
        assertTrue(TreasuryFloatRequestStatus.APPROVED.canExecute());
        assertFalse(TreasuryFloatRequestStatus.APPROVED.canApprove());
        assertTrue(TreasuryFloatRequestStatus.APPROVED.canCancel());
        assertFalse(TreasuryFloatRequestStatus.EXECUTED.canCancel());
        assertFalse(TreasuryFloatRequestStatus.CANCELLED.canExecute());
    }

    @Test
    void onlyPostedStepsCanBeReversed() {
        assertEquals(Set.of(TreasuryTransferStatus.SENT, TreasuryTransferStatus.RECEIVED), matching(TreasuryTransferStatus::canReverse));
        assertTrue(TreasuryFloatRequestStatus.EXECUTED.canReverse());
        assertFalse(TreasuryFloatRequestStatus.APPROVED.canReverse());
        assertFalse(TreasuryFloatRequestStatus.REVERSED.canReverse());
    }

    @Test
    void sameUserCannotTakeTwoStepsInARow() {
        final TreasuryWorkflowException exception = assertThrows(TreasuryWorkflowException.class,
                () -> TreasurySegregation.requireDifferentUser("transfer", 5L, "requested", 7L, "approve", 7L));
        assertEquals("error.msg.treasury.transfer.same.user", exception.getGlobalisationMessageCode());
    }

    @Test
    void differentUserOrNoPreviousUserIsAllowed() {
        assertDoesNotThrow(() -> TreasurySegregation.requireDifferentUser("transfer", 5L, "requested", 7L, "approve", 8L));
        assertDoesNotThrow(() -> TreasurySegregation.requireDifferentUser("transfer", 5L, "requested", null, "approve", 8L));
    }

    private static Set<TreasuryTransferStatus> matching(final Predicate<TreasuryTransferStatus> predicate) {
        final Set<TreasuryTransferStatus> result = EnumSet.noneOf(TreasuryTransferStatus.class);
        for (final TreasuryTransferStatus status : TreasuryTransferStatus.values()) {
            if (predicate.test(status)) {
                result.add(status);
            }
        }
        return result;
    }
}
