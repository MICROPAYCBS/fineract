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
import org.apache.fineract.treasury.domain.TreasuryCounterparty;

public record TreasuryCounterpartyData(Long id, String name, String shortCode, String counterpartyType, String rating,
        Long ratingCodeValueId, BigDecimal exposureLimit, String limitCurrencyCode, BigDecimal warningPercent, String status) {

    public static TreasuryCounterpartyData from(final TreasuryCounterparty counterparty) {
        return new TreasuryCounterpartyData(counterparty.getId(), counterparty.getName(), counterparty.getShortCode(),
                counterparty.getCounterpartyType().name(), counterparty.getRating(), counterparty.getRatingCodeValueId(),
                counterparty.getExposureLimit(), counterparty.getLimitCurrencyCode(), counterparty.getWarningPercent(),
                counterparty.getStatus().name());
    }
}
