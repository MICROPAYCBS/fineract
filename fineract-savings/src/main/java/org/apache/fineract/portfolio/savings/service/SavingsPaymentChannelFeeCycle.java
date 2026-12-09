/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.service;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountCharge;

/**
 * Rolls a monthly or annual channel fee past cycles whose due date fell inside a closed hold. Cycles already due before
 * the hold started are left in place so that outstanding amount stays collectible. No payment is posted.
 */
public final class SavingsPaymentChannelFeeCycle {

    private static final int MAX_CYCLES = 360;

    private SavingsPaymentChannelFeeCycle() {}

    public record HoldWindow(LocalDate start, LocalDate end) {
    }

    public static boolean fellDuringHold(final LocalDate dueDate, final LocalDate holdStart, final LocalDate holdEnd) {
        return dueDate != null && holdStart != null && holdEnd != null && !dueDate.isBefore(holdStart) && dueDate.isBefore(holdEnd);
    }

    /**
     * @return true when at least one cycle was skipped
     */
    public static boolean skipCyclesDuringHolds(final SavingsAccountCharge charge, final List<HoldWindow> holds) {
        if (charge == null || holds == null || holds.isEmpty() || !isPausableFee(charge)) {
            return false;
        }
        boolean moved = false;
        for (int guard = 0; guard < MAX_CYCLES && fallsInAnyHold(charge.getDueDate(), holds); guard++) {
            final LocalDate before = charge.getDueDate();
            charge.updateNextDueDateForRecurringFees();
            if (charge.getDueDate() == null || !charge.getDueDate().isAfter(before)) {
                break;
            }
            charge.resetPropertiesForRecurringFees();
            moved = true;
        }
        return moved;
    }

    public static boolean isPausableFee(final SavingsAccountCharge charge) {
        return (charge.isMonthlyFee() || charge.isAnnualFee()) && charge.isActive() && !charge.isRecurrenceEnded();
    }

    private static boolean fallsInAnyHold(final LocalDate dueDate, final List<HoldWindow> holds) {
        for (final HoldWindow hold : holds) {
            if (fellDuringHold(dueDate, hold.start(), hold.end())) {
                return true;
            }
        }
        return false;
    }
}
