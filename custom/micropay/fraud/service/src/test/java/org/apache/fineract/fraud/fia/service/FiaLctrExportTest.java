/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.fraud.fia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.fraud.fia.data.FiaReportData;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class FiaLctrExportTest {

    private static final FiaReportData REPORT = new FiaReportData(7L, "LCTR", "LCTR-2026-0001", "DRAFT", null, null, null, null,
            "2026-12-02", "2026-12-02", null, "2026-12-09", false, 5, null, null, null, null, null, "system", null, null, null, null, null,
            null, null, null, null, null, false, false, List.of(),
            List.of(new FiaTransactionData("SAVINGS", 41L, 3L, "000000011", "2026-12-02", "DEPOSIT", "IN", new BigDecimal("25000000"),
                    "UGX", new BigDecimal("25000000"), "Cash", "R-1", true, false, null, "=Brian Okello", FiaTransactionData.BASIS_SINGLE),
                    new FiaTransactionData("SAVINGS", 42L, 3L, "000000012", "2026-12-02", "DEPOSIT", "IN", new BigDecimal("100"), "USD",
                            null, "Cash", null, true, true, "Teller error", "=Brian Okello", FiaTransactionData.BASIS_NO_RATE)),
            List.of(), null);

    @Test
    void theCsvGivesEachLinesCustomerAndWhyItIsIncluded() {
        final String csv = FiaCsvWriter.write(REPORT);
        assertTrue(csv.contains("Period from,2026-12-02"));
        assertTrue(csv.contains("Transaction,Customer number,Customer,Account type"));
        assertTrue(csv.contains("41,3,\"'=Brian Okello\",SAVINGS"));
        assertTrue(csv.contains("At or above the threshold"));
        assertTrue(csv.contains("Teller error,No exchange rate: review"));
        assertTrue(!csv.contains("Grounds for suspicion"));
    }

    @Test
    void theWorkbookHasAReportSheetAndOneRowPerLine() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(FiaExcelWriter.write(REPORT)))) {
            assertEquals("LCTR-2026-0001", workbook.getSheet("Report").getRow(0).getCell(1).getStringCellValue());
            final Sheet lines = workbook.getSheet("Transactions");
            assertEquals(3, lines.getPhysicalNumberOfRows());
            assertEquals(25000000d, lines.getRow(1).getCell(9).getNumericCellValue());
            // text that looks like a formula stays text
            assertEquals("=Brian Okello", lines.getRow(1).getCell(2).getStringCellValue());
            assertEquals("Yes", lines.getRow(2).getCell(13).getStringCellValue());
        }
    }
}
