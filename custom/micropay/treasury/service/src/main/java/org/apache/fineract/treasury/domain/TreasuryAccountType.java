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
 * Where the cash of a treasury account sits.
 */
public enum TreasuryAccountType {

    BANK, //
    CENTRAL_BANK, //
    MOBILE_WALLET, //
    VAULT, //
    AGENT_FLOAT_POOL, //
    /** Money held in trust for e-money holders (NPS Act 2020 s.47, s.60); not the institution's own liquidity. */
    TRUST; //
}
