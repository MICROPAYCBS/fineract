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
 * How a bond's premium or discount, and a deal's deferred fees, are spread over its life: by the effective interest
 * method (the default), or evenly by days.
 */
public enum AmortisationMethod {

    EFFECTIVE_INTEREST, //
    STRAIGHT_LINE; //
}
