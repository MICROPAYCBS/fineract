/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.charge.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTier;
import org.apache.fineract.portfolio.charge.exception.ChargeTierNotFoundException;

/**
 * Lookup-style tier resolution: find the single band containing the base amount.
 */
public final class ChargeTierCalculator {

    private ChargeTierCalculator() {}

    /**
     * Returns the tier's configured amount value (flat fee or percentage rate, depending on charge calculation type).
     */
    public static BigDecimal resolveTierAmountOrPercentage(final Charge charge, final BigDecimal baseAmount) {
        return findMatchingTier(charge, baseAmount).getAmount();
    }

    /**
     * Returns the final charge monetary amount for the given base (applies % when calculation type is percentage).
     */
    public static BigDecimal resolveChargeAmount(final Charge charge, final BigDecimal baseAmount) {
        final ChargeTier tier = findMatchingTier(charge, baseAmount);
        final ChargeCalculationType calculationType = ChargeCalculationType.fromInt(charge.getChargeCalculation());
        if (calculationType.isFlat()) {
            return tier.getAmount();
        }
        final BigDecimal base = baseAmount == null ? BigDecimal.ZERO : baseAmount;
        return percentageOf(base, tier.getAmount());
    }

    public static ChargeTier findMatchingTier(final Charge charge, final BigDecimal baseAmount) {
        final List<ChargeTier> tiers = charge.getChargeTiers().stream()
                .sorted(Comparator.comparing(ChargeTier::getAmountRangeFrom, Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
        final BigDecimal base = baseAmount == null ? BigDecimal.ZERO : baseAmount;
        for (final ChargeTier tier : tiers) {
            if (tier.matches(base)) {
                return tier;
            }
        }
        throw new ChargeTierNotFoundException(charge.getId(), base);
    }

    private static BigDecimal percentageOf(final BigDecimal value, final BigDecimal percentage) {
        if (value == null || percentage == null) {
            return BigDecimal.ZERO;
        }
        return value.multiply(percentage).divide(BigDecimal.valueOf(100L), RoundingMode.HALF_EVEN);
    }
}
