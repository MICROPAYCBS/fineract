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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A counterparty's exposure: the asset deals approved, confirmed or settled with it. {@code utilisation} is the
 * exposure as a percentage of the limit, {@code available} the limit less the exposure; both {@code null} without a
 * limit.
 *
 * @param exposureCurrencyCode
 *            the currency of {@code exposure}: that of the limit, else that of the deals, or the base currency when
 *            they are in several
 * @param currenciesWithoutRate
 *            currencies of deals left out of {@code exposure} because they have no MID rate; {@code limitStatus} is
 *            then RATE_MISSING, unless the other deals are above the limit already
 */
public record TreasuryExposureData(Long counterpartyId, String shortCode, String name, String limitCurrencyCode, BigDecimal exposureLimit,
        BigDecimal warningPercent, String exposureCurrencyCode, BigDecimal exposure, BigDecimal utilisation, BigDecimal available,
        String limitStatus, List<String> currenciesWithoutRate, List<DealExposure> deals) {

    /** A deal in its own currency, and converted to {@code exposureCurrencyCode} (null without a rate). */
    public record DealExposure(Long dealId, String status, String currencyCode, BigDecimal amount, BigDecimal convertedAmount,
            LocalDate maturityDate) {
    }
}
