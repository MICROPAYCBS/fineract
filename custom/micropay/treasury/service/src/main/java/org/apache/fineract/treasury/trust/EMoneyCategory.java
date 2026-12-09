/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.trust;

/** Whose e-money it is (NPS Regulations 2021: customers, agents, and the rest such as merchants and suspense). */
public enum EMoneyCategory {

    CUSTOMER, //
    AGENT, //
    OTHER; //
}
