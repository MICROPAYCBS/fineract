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
 * A statement line; {@code amount} is positive for money into the account. {@code ageDays} is set while it is
 * unmatched.
 */
public record TreasuryStatementLineData(Long id, Long statementId, Long treasuryAccountId, int lineNumber, LocalDate transactionDate,
        LocalDate valueDate, BigDecimal amount, String description, String reference, BigDecimal runningBalance, String matchStatus,
        Long matchId, Long ageDays) {
}
