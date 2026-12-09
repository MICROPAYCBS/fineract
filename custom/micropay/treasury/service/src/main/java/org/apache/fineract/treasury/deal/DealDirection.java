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
 * ASSET deals place or invest our money with a counterparty and count towards its exposure limit; LIABILITY deals bring
 * money in (borrowings, credit line drawdowns).
 */
public enum DealDirection {

    ASSET, //
    LIABILITY; //
}
