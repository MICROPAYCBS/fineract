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

import org.apache.fineract.treasury.domain.TreasuryStatementFormat;

public record TreasuryStatementFormatData(Long id, String code, String name, String formatType, String delimiter, int headerRows,
        String dateFormat, String decimalSeparator, String dateColumn, String valueDateColumn, String descriptionColumn,
        String referenceColumn, String debitColumn, String creditColumn, String amountColumn, String balanceColumn, boolean invertAmount,
        boolean active) {

    public static TreasuryStatementFormatData from(final TreasuryStatementFormat format) {
        return new TreasuryStatementFormatData(format.getId(), format.getCode(), format.getName(), format.getFormatType().name(),
                format.getDelimiter(), format.getHeaderRows(), format.getDateFormat(), format.getDecimalSeparator(), format.getDateColumn(),
                format.getValueDateColumn(), format.getDescriptionColumn(), format.getReferenceColumn(), format.getDebitColumn(),
                format.getCreditColumn(), format.getAmountColumn(), format.getBalanceColumn(), format.isInvertAmount(), format.isActive());
    }
}
