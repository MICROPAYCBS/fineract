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
 * Where the cash flows of a ladder line come from.
 */
public enum LadderSourceCode {

    OPENING, //
    LOANS, //
    TERM_DEPOSITS, //
    SAVINGS, //
    DEALS, //
    AGENT_FLOAT, //
    COMMITMENTS, //
    FIXED, //
    TOTAL; //
}
