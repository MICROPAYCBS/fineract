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
 * A GL journal entry on a treasury account's GL account, office and currency that no active match ties. {@code amount}
 * is positive for a debit (money in), as statement lines are.
 */
public record TreasuryUnmatchedEntryData(Long journalEntryId, Long treasuryAccountId, LocalDate entryDate, BigDecimal amount,
        String transactionId, String referenceNumber, String description, long ageDays) {
}
