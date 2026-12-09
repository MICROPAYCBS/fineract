/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.stress;

/** A limit breach at a level, a stressed survival below a number of days, or an event declared by hand. */
public enum TriggerCondition {

    LIMIT_BREACH, //
    SURVIVAL_BELOW, //
    MANUAL; //
}
