/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.data;

/**
 * Where a blacklist entry came from. Entries from a watchlist match, a fraud alert or a credit bureau get the matching
 * tag set automatically.
 */
public enum BlacklistSourceType {

    MANUAL(null), //
    WATCHLIST(BlacklistFlag.SANCTIONS_MATCH), //
    FRAUD_ALERT(BlacklistFlag.FRAUD), //
    CREDIT_BUREAU(BlacklistFlag.CREDIT_BUREAU), //
    REGULATOR(null);

    private final BlacklistFlag impliedTag;

    BlacklistSourceType(BlacklistFlag impliedTag) {
        this.impliedTag = impliedTag;
    }

    /** The tag an entry from this source always carries, or null. */
    public BlacklistFlag impliedTag() {
        return impliedTag;
    }
}
