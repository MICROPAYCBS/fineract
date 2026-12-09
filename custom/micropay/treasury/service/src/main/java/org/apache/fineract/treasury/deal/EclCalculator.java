/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.deal;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * IFRS 9 expected credit loss: exposure at default x probability of default x loss given default. PD and LGD are
 * percentages; stage 1 takes the 12-month PD, stages 2 and 3 the lifetime PD.
 */
public final class EclCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private EclCalculator() {}

    public static BigDecimal ecl(final BigDecimal exposure, final BigDecimal pdPercent, final BigDecimal lgdPercent, final int scale) {
        if (exposure.signum() <= 0) {
            return BigDecimal.ZERO.setScale(scale);
        }
        return exposure.multiply(pdPercent).multiply(lgdPercent).divide(HUNDRED.multiply(HUNDRED), scale, RoundingMode.HALF_UP);
    }

    /** The PD of the stage: 12-month for stage 1, lifetime for stages 2 and 3. */
    public static BigDecimal pd(final int stage, final BigDecimal pd12Month, final BigDecimal pdLifetime) {
        return stage == 1 ? pd12Month : pdLifetime;
    }

    public static boolean validStage(final int stage) {
        return stage >= 1 && stage <= 3;
    }
}
