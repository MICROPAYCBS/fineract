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

import java.math.BigDecimal;

/** Which flows of a line a shock touches: inflows (positive), outflows (negative) or both. */
public enum ShockSide {

    INFLOW, //
    OUTFLOW, //
    BOTH; //

    public boolean matches(final BigDecimal signed) {
        return this == BOTH || (signed != null && (this == INFLOW ? signed.signum() > 0 : signed.signum() < 0));
    }
}
