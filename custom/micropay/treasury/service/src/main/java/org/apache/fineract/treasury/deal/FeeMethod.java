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
 * Fees paid on a deal are either expensed when it settles, or deferred and amortised over its life.
 */
public enum FeeMethod {

    EXPENSE_IMMEDIATELY, //
    AMORTISE; //
}
