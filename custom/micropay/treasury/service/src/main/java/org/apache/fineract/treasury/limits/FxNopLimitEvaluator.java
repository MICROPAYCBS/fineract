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

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.treasury.data.TreasuryFxPositionData;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.service.TreasuryFxConfig;
import org.apache.fineract.treasury.service.TreasuryFxPositionService;

/**
 * The net open position as a percentage of core capital, for the institution: FX_SINGLE_NOP in each foreign currency's
 * evaluation, FX_AGGREGATE_NOP (shorthand) in the base currency's.
 */
@RequiredArgsConstructor
abstract class FxNopLimitEvaluator implements LimitEvaluator {

    private final TreasuryFxPositionService positionService;
    private final TreasuryFxConfig fxConfig;

    @Override
    public List<Observation> observe(final TreasuryLimit limit, final EvaluationContext context) {
        final boolean base = context.currencyCode().equals(this.fxConfig.baseCurrency());
        if (!context.isInstitution() || base != (metric() == LimitMetric.FX_AGGREGATE_NOP)) {
            return List.of();
        }
        final TreasuryFxPositionData positions = this.positionService.positions(context.asOfDate(), null);
        if (positions.coreCapital() == null) {
            return List.of(LimitSubjects.unavailable(limit, context, "FX_POSITION", null, "No core capital in effect on "
                    + positions.coreCapitalAsOf() + " (" + positions.coreCapitalBasis() + " of " + context.asOfDate() + ")"));
        }
        if (base) {
            return List.of(LimitSubjects.observe(limit, context, positions.aggregateNopPercent(), "FX_POSITION", null,
                    "Longs " + LimitSubjects.amount(positions.sumOfLongs()) + ", shorts " + LimitSubjects.amount(positions.sumOfShorts())
                            + " " + positions.baseCurrency() + " against core capital " + LimitSubjects.amount(positions.coreCapital())
                            + " as at " + positions.coreCapitalAsOf()));
        }
        final TreasuryFxPositionData.Currency currency = positions.currencies().stream()
                .filter(c -> c.currencyCode().equals(context.currencyCode())).findFirst().orElse(null);
        if (currency == null || currency.nopPercent() == null) {
            return List.of(LimitSubjects.unavailable(limit, context, "FX_POSITION", null, "No MID rate of " + context.currencyCode()));
        }
        return List.of(LimitSubjects.observe(limit, context, currency.nopPercent(), "FX_POSITION", null,
                "Net " + LimitSubjects.amount(currency.netPosition()) + " " + currency.currencyCode() + " = "
                        + LimitSubjects.amount(currency.netBase()) + " " + positions.baseCurrency() + " at "
                        + LimitSubjects.amount(currency.midRate()) + (currency.rateStale() ? " (stale rate)" : "") + ", core capital "
                        + LimitSubjects.amount(positions.coreCapital()) + " as at " + positions.coreCapitalAsOf()));
    }
}
