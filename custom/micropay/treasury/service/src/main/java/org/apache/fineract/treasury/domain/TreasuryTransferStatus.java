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

/**
 * Life of a funding transfer: REQUESTED, APPROVED, SENT (in transit), RECEIVED; or CANCELLED before it is sent. Once
 * sent, a mistake is undone by a reversal, never by cancelling.
 */
public enum TreasuryTransferStatus {

    REQUESTED, //
    APPROVED, //
    SENT, //
    RECEIVED, //
    CANCELLED, //
    REVERSED; //

    public boolean canApprove() {
        return this == REQUESTED;
    }

    public boolean canSend() {
        return this == APPROVED;
    }

    public boolean canReceive() {
        return this == SENT;
    }

    public boolean canCancel() {
        return this == REQUESTED || this == APPROVED;
    }

    /** A sent or received transfer is undone by reversing its postings. */
    public boolean canReverse() {
        return this == SENT || this == RECEIVED;
    }
}
