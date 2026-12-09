/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

/**
 * A top-up is a deposit into the agent's float savings account, a sweep is a withdrawal from it; both with the treasury
 * float payment type, so the other leg lands on the agent float's treasury account.
 */
public enum TreasuryFloatRequestType {

    TOPUP, //
    SWEEP; //
}
