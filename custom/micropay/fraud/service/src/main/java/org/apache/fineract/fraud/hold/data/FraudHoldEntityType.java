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
 * What a fraud hold is placed on. A client hold blocks debits on all of the client's active savings accounts; a loan
 * hold flags the loan as fraud.
 */
public enum FraudHoldEntityType {
    CLIENT, SAVINGS_ACCOUNT, LOAN
}
