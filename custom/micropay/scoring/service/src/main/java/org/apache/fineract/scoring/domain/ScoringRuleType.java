/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.domain;

/**
 * Knock-out and refer rules evaluated before the scorecard points. {@link #CHARACTERISTIC} compares any scoring input
 * against a threshold; the others check facts that are not numeric inputs.
 */
public enum ScoringRuleType {
    /** The client has an active identifier whose expiry date is before the business date. */
    EXPIRED_ID,
    /** The client is on the Micropay blacklist with block_loan_application set. */
    BLACKLISTED,
    /** The client's customer class is marked not loan eligible. */
    CUSTOMER_CLASS_NOT_ELIGIBLE,
    /** A characteristic compared with a threshold using an operator. */
    CHARACTERISTIC
}
