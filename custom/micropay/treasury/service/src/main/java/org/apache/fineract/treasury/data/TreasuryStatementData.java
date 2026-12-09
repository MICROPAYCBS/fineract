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

public record TreasuryStatementData(Long id, Long treasuryAccountId, String treasuryAccountCode, String formatCode,
        String statementReference, String fileName, String currencyCode, LocalDate periodFrom, LocalDate periodTo,
        BigDecimal openingBalance, BigDecimal closingBalance, int lineCount, long unmatchedLines, String status, Long importedBy,
        LocalDate importedOnDate) {
}
