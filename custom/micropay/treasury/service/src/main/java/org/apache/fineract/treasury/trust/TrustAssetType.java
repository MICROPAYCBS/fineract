/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.trust;

/**
 * What a trust asset is. NPS Act 2020 s.60(1)-(2): e-money is backed 100% by unencumbered liquid assets, that is cash
 * withdrawable on demand, treasury bills and treasury bonds; a term deposit is held in trust but is not liquid.
 */
public enum TrustAssetType {

    DEMAND_DEPOSIT(true), //
    TERM_DEPOSIT(false), //
    TREASURY_BILL(true), //
    TREASURY_BOND(true); //

    private final boolean liquid;

    TrustAssetType(final boolean liquid) {
        this.liquid = liquid;
    }

    public boolean liquid() {
        return this.liquid;
    }

    /** Bills and bonds are claims on the government, not on an institution holding trust money. */
    public boolean atAnInstitution() {
        return this == DEMAND_DEPOSIT || this == TERM_DEPOSIT;
    }
}
