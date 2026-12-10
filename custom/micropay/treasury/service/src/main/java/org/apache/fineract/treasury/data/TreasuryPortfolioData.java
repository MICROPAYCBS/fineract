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
 * Settled asset holdings on a date with their measurement: amortised cost, fair value and its adjustment, OCI reserve,
 * IFRS 9 stage and loss allowance, and the nominal pledged and unencumbered. Amounts are as last posted (the accrual,
 * valuation and ECL jobs); pledges are as at the date.
 *
 * @param totals
 *            one row per currency
 */
public record TreasuryPortfolioData(LocalDate date, String currencyCode, List<Holding> holdings, List<Total> totals) {

    /**
     * @param amortisedCost
     *            clean amortised cost: principal plus premium less discount (bills: their carrying amount)
     * @param grossCarryingAmount
     *            amortised cost with accrued interest and deferred fees, the exposure for expected credit losses
     * @param carryingAmount
     *            what the balance sheet shows: gross carrying amount plus fair value adjustment, less the loss
     *            allowance for holdings at amortised cost
     * @param fairValue
     *            clean fair value of the last valuation; null for holdings not at fair value
     */
    @Schema(name = "TreasuryPortfolioHolding")
    public record Holding(Long dealId, String dealTypeCode, String instrumentKind, String counterpartyShortCode, String currencyCode,
            String instrumentId, String classification, LocalDate maturityDate, BigDecimal nominal, BigDecimal amortisedCost,
            BigDecimal accruedInterest, BigDecimal grossCarryingAmount, BigDecimal fairValue, LocalDate lastValuationDate,
            BigDecimal fairValueAdjustment, BigDecimal ociReserve, int eclStage, BigDecimal eclAllowance, BigDecimal carryingAmount,
            BigDecimal pledged, BigDecimal unencumbered) {
    }

    public record Total(String currencyCode, int holdings, BigDecimal nominal, BigDecimal amortisedCost, BigDecimal grossCarryingAmount,
            BigDecimal fairValueAdjustment, BigDecimal ociReserve, BigDecimal eclAllowance, BigDecimal carryingAmount, BigDecimal pledged,
            BigDecimal unencumbered) {
    }
}
