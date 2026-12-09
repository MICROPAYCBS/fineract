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
 * EXPECTED until paid; PARTIAL when part of it was paid; SETTLED when paid in full; CANCELLED when the deal was
 * terminated before it fell due.
 */
public enum CashflowStatus {

    EXPECTED, //
    PARTIAL, //
    SETTLED, //
    CANCELLED; //

    public boolean isOpen() {
        return this == EXPECTED || this == PARTIAL;
    }
}
