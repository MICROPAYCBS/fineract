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
 * SIMPLE interest on the principal by the day count; DISCOUNT_YIELD for instruments bought below face and repaid at
 * face (treasury bills); COUPON for periodic coupons on face value (bonds).
 */
public enum InterestMethod {

    SIMPLE, //
    DISCOUNT_YIELD, //
    COUPON; //
}
