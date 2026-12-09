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
 * Life of an agent float top-up or sweep: REQUESTED, APPROVED, EXECUTED; or CANCELLED before it is executed.
 */
public enum TreasuryFloatRequestStatus {

    REQUESTED, //
    APPROVED, //
    EXECUTED, //
    CANCELLED, //
    REVERSED; //

    public boolean canApprove() {
        return this == REQUESTED;
    }

    public boolean canExecute() {
        return this == APPROVED;
    }

    public boolean canCancel() {
        return this == REQUESTED || this == APPROVED;
    }

    /** An executed request is undone by undoing its savings transaction. */
    public boolean canReverse() {
        return this == EXECUTED;
    }
}
