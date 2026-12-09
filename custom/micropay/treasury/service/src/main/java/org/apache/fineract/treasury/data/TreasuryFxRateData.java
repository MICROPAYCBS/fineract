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
import java.time.OffsetDateTime;

/** An exchange rate: units of the base currency for one unit of the quote currency. */
public record TreasuryFxRateData(Long id, String baseCurrency, String quoteCurrency, LocalDate rateDate, String rateType, BigDecimal rate,
        String source, String status, String note, Long createdBy, OffsetDateTime createdOnUtc, Long supersededBy) {
}
