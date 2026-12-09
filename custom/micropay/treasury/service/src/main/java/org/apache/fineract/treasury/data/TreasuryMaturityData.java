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

/**
 * A cash flow falling due: {@code direction} ASSET is money we receive, LIABILITY money we pay. {@code status} is the
 * deal's; {@code cashflowStatus} (EXPECTED, PARTIAL, SETTLED, CANCELLED) and {@code settledAmount} the flow's.
 */
public record TreasuryMaturityData(LocalDate dueDate, Long dealId, String dealTypeCode, String instrumentKind, String direction,
        String counterpartyShortCode, String currencyCode, String flowType, BigDecimal amount, String status, Long cashflowId,
        String cashflowStatus, BigDecimal settledAmount) {
}
