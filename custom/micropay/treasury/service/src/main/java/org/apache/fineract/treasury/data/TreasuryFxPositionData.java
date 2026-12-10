/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Currency positions on a date: per currency the GL assets and liabilities, the net position in the currency and in
 * base at MID, with transfers pending and unsettled deals as memo items; the single currency and aggregate (shorthand)
 * net open positions as a percentage of core capital.
 */
public record TreasuryFxPositionData(LocalDate asOfDate, String baseCurrency, Long officeId, BigDecimal coreCapital,
        LocalDate coreCapitalEffectiveDate, List<Currency> currencies, BigDecimal sumOfLongs, BigDecimal sumOfShorts,
        BigDecimal aggregateNop, BigDecimal aggregateNopPercent, String coreCapitalBasis, LocalDate coreCapitalAsOf) {

    @Schema(name = "TreasuryFxPositionCurrency")

    public record Currency(String currencyCode, boolean base, BigDecimal assets, BigDecimal liabilities, BigDecimal netPosition,
            BigDecimal pendingIn, BigDecimal pendingOut, BigDecimal unsettledDeals, BigDecimal midRate, LocalDate rateDate,
            boolean rateStale, BigDecimal netBase, String side, BigDecimal nopPercent) {
    }
}
