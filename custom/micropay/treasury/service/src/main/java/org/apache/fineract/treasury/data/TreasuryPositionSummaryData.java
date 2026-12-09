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
import java.util.List;

/**
 * Total position of the active treasury accounts of one office and currency.
 */
public record TreasuryPositionSummaryData(Long officeId, String officeName, String currencyCode, int accountCount, BigDecimal balance,
        BigDecimal pendingIn, BigDecimal pendingOut, BigDecimal projectedBalance, int accountsBelowMin, int accountsAboveMax,
        List<TreasuryPositionData> accounts) {
}
