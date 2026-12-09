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

/**
 * How to read one bank's CSV export. Column references are 1-based numbers or, when the file has a header row, the
 * header text (case-insensitive). The amount comes either from one signed {@code amountColumn} or from separate
 * {@code debitColumn} (money out) and {@code creditColumn} (money in).
 *
 * @param invertAmount
 *            for exports that show money in as negative in the amount column
 */
public record CsvStatementFormat(char delimiter, int headerRows, String dateFormat, char decimalSeparator, String dateColumn,
        String valueDateColumn, String descriptionColumn, String referenceColumn, String debitColumn, String creditColumn,
        String amountColumn, String balanceColumn, boolean invertAmount) {
}
