/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.statement;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A statement as read from a file, before it is checked or stored. Amounts are signed from the account holder's side:
 * positive is money into the account (a bank credit, our GL debit), negative is money out.
 *
 * @param currencyCode
 *            from the file when it has one (MT940), else {@code null}
 * @param openingBalance
 *            from the file, or {@code null} when the format has none
 * @param closingBalance
 *            from the file, or {@code null} when the format has none
 */
public record ParsedStatement(String statementReference, String accountIdentification, String currencyCode, BigDecimal openingBalance,
        BigDecimal closingBalance, List<Line> lines) {

    /**
     * @param lineNumber
     *            1-based position in the file (row for CSV, entry for MT940)
     * @param balance
     *            running balance after the line, when the file has one
     */
    public record Line(int lineNumber, LocalDate transactionDate, LocalDate valueDate, BigDecimal amount, String description,
            String reference, BigDecimal balance) {
    }

    public LocalDate periodFrom() {
        return this.lines.stream().map(Line::transactionDate).min(LocalDate::compareTo).orElse(null);
    }

    public LocalDate periodTo() {
        return this.lines.stream().map(Line::transactionDate).max(LocalDate::compareTo).orElse(null);
    }
}
