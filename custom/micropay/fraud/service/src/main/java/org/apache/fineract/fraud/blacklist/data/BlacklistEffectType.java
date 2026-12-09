/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.data;

/**
 * A change a blacklist entry made to a savings account. Withdrawals and transfers block debits, deposits block credits.
 */
public enum BlacklistEffectType {
    SAVINGS_DEBIT_BLOCK, SAVINGS_CREDIT_BLOCK
}
