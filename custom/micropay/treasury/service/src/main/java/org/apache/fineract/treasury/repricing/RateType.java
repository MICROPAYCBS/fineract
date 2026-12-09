/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.repricing;

/**
 * How a position's rate moves: FIXED until it falls due or matures, FLOATING at its next reset, ADMINISTERED when the
 * institution sets it (demand savings, by assumption), NON_SENSITIVE when it does not move with rates (cash, non
 * performing loans).
 */
public enum RateType {

    FIXED, //
    FLOATING, //
    ADMINISTERED, //
    NON_SENSITIVE; //

    public boolean isSensitive() {
        return this != NON_SENSITIVE;
    }
}
