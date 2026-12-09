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

/** The level a value has crossed: the warning level, or the hard limit. */
public enum LimitLevel {

    WARNING, //
    HARD; //

    public boolean isAbove(final LimitLevel other) {
        return other == null || ordinal() > other.ordinal();
    }
}
