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
 * IFRS 9 measurement category of a deal; only recorded until valuation arrives.
 */
public enum DealClassification {

    AMORTISED_COST, //
    FVOCI, //
    FVTPL; //
}
