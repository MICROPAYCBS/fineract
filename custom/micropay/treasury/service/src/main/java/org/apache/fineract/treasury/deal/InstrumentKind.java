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
 * What a deal type trades; it fixes the direction and the interest method.
 */
public enum InstrumentKind {

    MONEY_MARKET_PLACEMENT(DealDirection.ASSET, InterestMethod.SIMPLE), //
    FIXED_DEPOSIT_PLACED(DealDirection.ASSET, InterestMethod.SIMPLE), //
    TREASURY_BILL(DealDirection.ASSET, InterestMethod.DISCOUNT_YIELD), //
    GOVERNMENT_BOND(DealDirection.ASSET, InterestMethod.COUPON), //
    BORROWING(DealDirection.LIABILITY, InterestMethod.SIMPLE), //
    CREDIT_LINE_DRAWDOWN(DealDirection.LIABILITY, InterestMethod.SIMPLE); //

    private final DealDirection direction;
    private final InterestMethod interestMethod;

    InstrumentKind(final DealDirection direction, final InterestMethod interestMethod) {
        this.direction = direction;
        this.interestMethod = interestMethod;
    }

    public DealDirection direction() {
        return this.direction;
    }

    public InterestMethod interestMethod() {
        return this.interestMethod;
    }

    public boolean isAsset() {
        return this.direction == DealDirection.ASSET;
    }

    /** Only borrowings and drawdowns may repay principal in instalments. */
    public boolean mayAmortise() {
        return this.direction == DealDirection.LIABILITY;
    }
}
