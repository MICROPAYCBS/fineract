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
 * What a limit covers. INSTITUTION and CURRENCY read the institution's runs and data (CURRENCY names its currency);
 * OFFICE an office's runs and data; COUNTERPARTY and ACCOUNT one counterparty or treasury account.
 */
public enum LimitScopeType {

    INSTITUTION, //
    CURRENCY, //
    OFFICE, //
    COUNTERPARTY, //
    ACCOUNT; //

    public boolean needsScopeId() {
        return this == OFFICE || this == COUNTERPARTY || this == ACCOUNT;
    }
}
