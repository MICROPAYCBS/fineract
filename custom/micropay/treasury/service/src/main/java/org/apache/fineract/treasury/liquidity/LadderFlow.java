/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A dated cash flow from a ladder source, signed: inflows positive, outflows negative. {@code date} null means on
 * demand (the first bucket); a date on or before the as-of date also falls in the first bucket. A flow is either
 * contractual or behavioural, the adjustment an assumption makes.
 */
public record LadderFlow(LadderSourceCode source, String lineCode, Long productId, String productName, LocalDate date, BigDecimal amount,
        boolean behavioural) {

    public static LadderFlow contractual(final LadderSourceCode source, final String lineCode, final Long productId,
            final String productName, final LocalDate date, final BigDecimal amount) {
        return new LadderFlow(source, lineCode, productId, productName, date, amount, false);
    }

    public static LadderFlow behavioural(final LadderSourceCode source, final String lineCode, final Long productId,
            final String productName, final LocalDate date, final BigDecimal amount) {
        return new LadderFlow(source, lineCode, productId, productName, date, amount, true);
    }
}
