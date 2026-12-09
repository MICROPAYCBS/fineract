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
 * Whether a ratio must stay at or above its limit (MIN, a liquidity ratio) or at or below it (MAX, advances to
 * deposits).
 */
public enum RatioDirection {

    MIN, //
    MAX; //
}
