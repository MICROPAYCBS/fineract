/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

/**
 * What a behavioural assumption adjusts; rates are percentages.
 */
public enum AssumptionType {

    RUN_OFF, //
    CORE_SHARE, //
    PREPAYMENT, //
    ROLLOVER, //
    ARREARS_HAIRCUT, //
    DRAWDOWN, //
    FLOAT_DEMAND, //
    /**
     * Repricing: the share of a balance (SAVINGS per product, or OPENING bank and BoU balances) repricing in a bucket.
     */
    REPRICING_DIST, //
    /** Repricing: the share of a loan's principal that is NON_SENSITIVE in a days-in-arrears band. */
    REPRICING_NON_SENSITIVE; //
}
