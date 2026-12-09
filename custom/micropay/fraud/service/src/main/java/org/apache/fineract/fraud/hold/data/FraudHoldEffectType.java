/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.data;

/**
 * A change a hold made to a core Fineract account, recorded so that releasing the hold reverts only that change.
 */
public enum FraudHoldEffectType {
    SAVINGS_DEBIT_BLOCK, LOAN_FRAUD_FLAG
}
