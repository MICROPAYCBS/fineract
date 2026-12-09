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
 * What a ratio component sums: GL account balances, an asset class of the rule set, or a ladder figure.
 */
public enum ComponentType {

    GL_ACCOUNT, //
    ASSET_CLASS, //
    LADDER_METRIC; //
}
