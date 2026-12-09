/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.stress;

/** Where contingency funding comes from. */
public enum FundingSourceType {

    COMMITTED_LINE_RECEIVED, //
    UNCOMMITTED_LINE, //
    REPO_BOU, //
    ASSET_SALE, //
    SHAREHOLDER, //
    DEPOSIT_DRIVE, //
    OTHER; //

    /**
     * Whether a line of the type counts as counterbalancing capacity in stress unless set otherwise: only committed
     * lines received do; the others are in the plan's total but not relied on.
     */
    public boolean countsAsCapacityByDefault() {
        return this == COMMITTED_LINE_RECEIVED;
    }
}
