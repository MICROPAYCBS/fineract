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
 * A counterparty limit against its exposure with a new deal added.
 */
public final class LimitCheck {

    private LimitCheck() {}

    public enum Outcome {
        /** No limit set, or below the warning level. */
        OK,
        /** At or above the warning percentage of the limit, within the limit. */
        WARNING,
        /** Above the limit. */
        EXCEEDED
    }

    /**
     * @param utilisation
     *            exposure after the deal as a percentage of the limit, 2 decimals; {@code null} without a limit
     * @param exposureInDealCurrency
     *            the part of the exposure after the deal that is in the currency of the deal itself, not converted
     */
    public record Result(Outcome outcome, BigDecimal exposureAfter, BigDecimal utilisation, BigDecimal available,
            BigDecimal exposureInDealCurrency) {

        public Result inDealCurrency(final BigDecimal exposure) {
            return new Result(this.outcome, this.exposureAfter, this.utilisation, this.available, exposure);
        }
    }

    /**
     * The limit against an exposure of which some deals could not be converted. What is known may already be above the
     * limit; otherwise neither the utilisation nor what is available can be told.
     */
    public static Result evaluateKnownPart(final BigDecimal limit, final BigDecimal warningPercent, final BigDecimal knownExposure) {
        final Result result = evaluate(limit, warningPercent, knownExposure, BigDecimal.ZERO);
        return result.outcome() == Outcome.EXCEEDED ? result : new Result(Outcome.OK, knownExposure, null, null, knownExposure);
    }

    public static Result evaluate(final BigDecimal limit, final BigDecimal warningPercent, final BigDecimal currentExposure,
            final BigDecimal dealAmount) {
        final BigDecimal after = currentExposure.add(dealAmount);
        if (limit == null) {
            return new Result(Outcome.OK, after, null, null, after);
        }
        final BigDecimal utilisation = limit.signum() == 0 ? (after.signum() > 0 ? BigDecimal.valueOf(100_000) : BigDecimal.ZERO)
                : after.multiply(BigDecimal.valueOf(100)).divide(limit, 2, RoundingMode.HALF_UP);
        final Outcome outcome = after.compareTo(limit) > 0 ? Outcome.EXCEEDED
                : utilisation.compareTo(warningPercent) >= 0 ? Outcome.WARNING : Outcome.OK;
        return new Result(outcome, after, utilisation, limit.subtract(after), after);
    }
}
