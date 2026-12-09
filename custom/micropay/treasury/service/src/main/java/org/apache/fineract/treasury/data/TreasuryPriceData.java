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
import org.apache.fineract.treasury.domain.TreasuryPrice;

public record TreasuryPriceData(Long id, String instrumentId, LocalDate priceDate, BigDecimal cleanPrice, BigDecimal yield, String source,
        Long enteredBy) {

    public static TreasuryPriceData from(final TreasuryPrice price) {
        return new TreasuryPriceData(price.getId(), price.getInstrumentId(), price.getPriceDate(), price.getCleanPrice(),
                price.getYieldRate(), price.getSource().name(), price.getEnteredBy());
    }
}
