/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.deal;

/**
 * Life of a deal: CAPTURED, APPROVED, CONFIRMED (by the counterparty), SETTLED (cash moved); REJECTED at approval, or
 * CANCELLED before settlement. MATURED, TERMINATED and ROLLED_OVER follow settlement and come with accrual and maturity
 * processing.
 */
public enum DealStatus {

    CAPTURED, //
    APPROVED, //
    CONFIRMED, //
    SETTLED, //
    REJECTED, //
    CANCELLED, //
    MATURED, //
    TERMINATED, //
    ROLLED_OVER; //

    public boolean canUpdate() {
        return this == CAPTURED;
    }

    public boolean canApprove() {
        return this == CAPTURED;
    }

    public boolean canReject() {
        return this == CAPTURED;
    }

    public boolean canConfirm() {
        return this == APPROVED;
    }

    public boolean canSettle() {
        return this == CONFIRMED;
    }

    public boolean canCancel() {
        return this == CAPTURED || this == APPROVED || this == CONFIRMED;
    }

    /** Deals with cash still to move: not yet settled, or settled and not yet at their end. */
    public boolean isOpen() {
        return canCancel() || this == SETTLED;
    }

    /** Deals that use a counterparty's limit. */
    public boolean countsTowardsExposure() {
        return this == APPROVED || this == CONFIRMED || this == SETTLED;
    }
}
