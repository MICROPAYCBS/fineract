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
 * Who asked for the hold: an analyst, the fraud scoring service, or watchlist screening.
 */
public enum FraudHoldSource {
    MANUAL, FRAUD_ENGINE, WATCHLIST
}
