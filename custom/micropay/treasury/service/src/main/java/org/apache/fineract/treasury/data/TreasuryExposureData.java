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
 */
public record TreasuryExposureData(Long counterpartyId, String shortCode, String name, String limitCurrencyCode, BigDecimal exposureLimit,
        BigDecimal warningPercent, BigDecimal exposure, BigDecimal utilisation, BigDecimal available, String limitStatus,
        List<DealExposure> deals) {

    public record DealExposure(Long dealId, String status, String currencyCode, BigDecimal amount, LocalDate maturityDate) {
    }
}
