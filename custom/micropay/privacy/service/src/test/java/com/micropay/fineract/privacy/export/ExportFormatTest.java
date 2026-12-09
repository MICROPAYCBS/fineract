/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExportFormatTest {

    @Test
    void keysBecomeCamelCase() {
        assertEquals("dateOfBirth", ExportFormat.camel("date_of_birth"));
        assertEquals("addressLine1", ExportFormat.camel("ADDRESS_LINE_1"));
        assertEquals("id", ExportFormat.camel("id"));
    }

    @Test
    void valuesAreReadable() {
        assertEquals("2026-12-03", ExportFormat.value(Date.valueOf(LocalDate.of(2026, 12, 3))));
        assertEquals("2026-12-03T13:05:00Z", ExportFormat.value(Timestamp.valueOf(LocalDateTime.of(2026, 12, 3, 13, 5))));
        assertEquals("1500.5", ExportFormat.value(new BigDecimal("1500.500000")));
        assertEquals("Closed obligations met", ExportFormat.humanize("CLOSED_OBLIGATIONS_MET"));
        assertEquals("Repayment", ExportFormat.loanTransactionType(2));
        assertEquals("Type 99", ExportFormat.loanTransactionType(99));
    }

    @Test
    void holdsAndAccrualsAreLeftOut() {
        assertTrue(ExportFormat.EXCLUDED_SAVINGS_TRANSACTION_TYPES.contains(20), "amount hold");
        assertTrue(ExportFormat.EXCLUDED_SAVINGS_TRANSACTION_TYPES.contains(21), "amount release");
        assertFalse(ExportFormat.EXCLUDED_SAVINGS_TRANSACTION_TYPES.contains(1), "deposits are exported");
        assertTrue(ExportFormat.EXCLUDED_LOAN_TRANSACTION_TYPES.contains(10), "loan accrual");
    }

    @Test
    void rowsKeepTheirShape() {
        final Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("first_name", "Amina");
        raw.put("middle_name", null);
        final Map<String, Object> row = ExportFormat.row(raw);
        assertEquals("Amina", row.get("firstName"));
        assertTrue(row.containsKey("middleName"));
    }
}
