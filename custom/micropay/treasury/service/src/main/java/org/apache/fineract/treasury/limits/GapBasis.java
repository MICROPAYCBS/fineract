/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.limits;

/**
 * What a gap in percent is a percentage of: the ladder's total outflows (its liabilities over every bucket), or the
 * outflows of the savings and term deposit lines (its deposits).
 */
public enum GapBasis {

    TOTAL_OUTFLOWS, //
    DEPOSIT_OUTFLOWS; //
}
