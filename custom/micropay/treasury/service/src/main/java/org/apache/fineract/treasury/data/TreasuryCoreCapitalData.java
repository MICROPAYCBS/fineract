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

/** Core capital from an effective date, in the base currency. */
public record TreasuryCoreCapitalData(Long id, LocalDate effectiveDate, BigDecimal amount, String currencyCode, String note, Long createdBy,
        OffsetDateTime createdOnUtc) {
}
