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
 * Reconciliation state of one treasury account. {@code lastReconciledDate} is the end of the last statement up to which
 * every statement is fully matched or explained; the balances compare that statement's closing balance with the GL
 * balance on the same date.
 */
public record TreasuryReconciliationData(Long treasuryAccountId, String code, int statementCount, int reconciledStatementCount,
        LocalDate lastReconciledDate, BigDecimal statementBalance, BigDecimal glBalance, BigDecimal difference,
        long unmatchedStatementLines, long unmatchedJournalEntries, LocalDate reconciliationFrom) {
}
