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
 * What a compliance run computed.
 */
public enum RunType {

    LADDER, //
    RATIOS, //
    RETURN, //
    STRESS, //
    REPRICING, //
    /** The daily e-money trust reconciliation (NPS Regulations 2021 reg 22(5)). */
    TRUST_RECON; //
}
