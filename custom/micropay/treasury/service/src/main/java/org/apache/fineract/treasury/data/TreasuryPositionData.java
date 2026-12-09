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
 * Live position of one treasury account. {@code balance} is the GL balance (debits less credits) of the account's GL
 * account in its office and currency; {@code projectedBalance} adds transfers in transit. The level status compares
 * {@code balance} with the minimum and maximum. {@code lastReconciledDate} and {@code unreconciledCount} (statement
 * lines and GL entries not matched) come from the statement reconciliation.
 */
public record TreasuryPositionData(Long treasuryAccountId, String code, String name, String accountType, Long officeId, String officeName,
        String currencyCode, Long glAccountId, String glAccountCode, BigDecimal balance, BigDecimal pendingIn, BigDecimal pendingOut,
        BigDecimal projectedBalance, BigDecimal minBalance, BigDecimal maxBalance, String levelStatus, LocalDate lastSnapshotDate,
        BigDecimal lastSnapshotBalance, String lastSnapshotLevelStatus, LocalDate lastReconciledDate, Long unreconciledCount) {
}
