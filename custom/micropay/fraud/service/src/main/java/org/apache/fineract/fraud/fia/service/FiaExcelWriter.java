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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.fraud.fia.data.FiaReportData;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * A report as an Excel workbook, for review: a Report sheet with the report's fields and a Transactions sheet with one
 * row per line, amounts as numbers. Text that a spreadsheet would run as a formula is stored as text.
 */
public final class FiaExcelWriter {

    private FiaExcelWriter() {}

    public static byte[] write(FiaReportData report) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            final CellStyle bold = workbook.createCellStyle();
            final Font font = workbook.createFont();
            font.setBold(true);
            bold.setFont(font);
            final CellStyle money = workbook.createCellStyle();
            money.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
            final boolean lctr = FiaReportType.LCTR.name().equals(report.reportType());

            final Sheet summary = workbook.createSheet("Report");
            int r = 0;
            r = field(summary, r, bold, "Reference", report.reference());
            r = field(summary, r, bold, "Report type", report.reportType());
            r = field(summary, r, bold, "Status", report.status());
            if (lctr) {
                r = field(summary, r, bold, "Period from", report.periodFrom());
                r = field(summary, r, bold, "Period to", report.periodTo());
            } else {
                r = field(summary, r, bold, "Customer", report.clientName());
                r = field(summary, r, bold, "Suspicion formed on", report.suspicionFormedOn());
            }
            r = field(summary, r, bold, "Due on", report.dueOn());
            r = field(summary, r, bold, "FIA reference", report.fiaReference());
            r = field(summary, r, bold, "Submitted on", report.submittedOn());
            r = field(summary, r, bold, "Prepared by", report.createdBy());
            r = field(summary, r, bold, "Approved by", report.approvedBy());
            r = field(summary, r, bold, "Approved on", report.approvedOn());
            r = field(summary, r, bold, "XML SHA-256", report.payloadSha256());
            final long included = report.transactions().stream().filter(t -> !t.excluded()).count();
            r = field(summary, r, bold, "Transactions included", String.valueOf(included));
            field(summary, r, bold, "Transactions excluded", String.valueOf(report.transactions().size() - included));
            summary.setColumnWidth(0, 24 * 256);
            summary.setColumnWidth(1, 70 * 256);

            final Sheet lines = workbook.createSheet("Transactions");
            final List<String> header = new ArrayList<>(
                    List.of("Date", "Customer number", "Customer", "Account type", "Account", "Type", "Direction", "Amount", "Currency",
                            "Amount (local)", "Payment type", "Receipt", "Transaction", "Excluded", "Exclusion reason"));
            if (lctr) {
                header.add("Included because");
            }
            final Row head = lines.createRow(0);
            for (int i = 0; i < header.size(); i++) {
                final Cell cell = head.createCell(i);
                cell.setCellValue(header.get(i));
                cell.setCellStyle(bold);
            }
            int n = 1;
            for (FiaTransactionData t : report.transactions()) {
                final Row row = lines.createRow(n++);
                int c = 0;
                text(row, c++, t.transactionDate());
                text(row, c++, t.clientId() == null ? null : String.valueOf(t.clientId()));
                text(row, c++, t.clientName() != null ? t.clientName() : report.clientName());
                text(row, c++, t.accountType());
                text(row, c++, t.accountNo());
                text(row, c++, t.transactionType());
                text(row, c++, t.direction());
                number(row, c++, t.amount(), money);
                text(row, c++, t.currency());
                number(row, c++, t.amountLocal(), money);
                text(row, c++, t.paymentType());
                text(row, c++, t.receiptNumber());
                text(row, c++, String.valueOf(t.transactionId()));
                text(row, c++, t.excluded() ? "Yes" : "No");
                text(row, c++, t.excludeReason());
                if (lctr) {
                    text(row, c, FiaCsvWriter.basis(t.basis()));
                }
            }
            for (int i = 0; i < header.size(); i++) {
                lines.setColumnWidth(i, (i == 2 || i == 14 ? 30 : 16) * 256);
            }
            lines.createFreezePane(0, 1);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not write the Excel file", e);
        }
    }

    private static int field(Sheet sheet, int r, CellStyle bold, String name, String value) {
        final Row row = sheet.createRow(r);
        final Cell label = row.createCell(0);
        label.setCellValue(name);
        label.setCellStyle(bold);
        text(row, 1, value);
        return r + 1;
    }

    private static void text(Row row, int column, String value) {
        if (value != null) {
            // stored as a string cell, never a formula
            row.createCell(column).setCellValue(value);
        }
    }

    private static void number(Row row, int column, BigDecimal value, CellStyle style) {
        if (value != null) {
            final Cell cell = row.createCell(column);
            cell.setCellValue(value.doubleValue());
            cell.setCellStyle(style);
        }
    }
}
