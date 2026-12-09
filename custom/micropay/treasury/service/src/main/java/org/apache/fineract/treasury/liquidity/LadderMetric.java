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
 * A figure from the ladder run over the buckets within a number of days, opening stock left out. NET_OUTFLOWS is
 * outflows less inflows, inflows capped at 75% of outflows (the LCR convention).
 */
public enum LadderMetric {

    INFLOWS, //
    OUTFLOWS, //
    NET_OUTFLOWS; //
}
