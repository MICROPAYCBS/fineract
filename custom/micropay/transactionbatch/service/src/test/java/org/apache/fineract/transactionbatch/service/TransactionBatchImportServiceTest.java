/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.service;

import static org.apache.fineract.transactionbatch.service.BatchWorld.EXPENSE;
import static org.apache.fineract.transactionbatch.service.BatchWorld.KAMPALA;
import static org.apache.fineract.transactionbatch.service.BatchWorld.SAVINGS;
import static org.apache.fineract.transactionbatch.service.BatchWorld.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.verify;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TransactionBatchImportServiceTest {

    private static final String HEADER = "Account Type,Account Number,Transaction Type,Amount,Currency,Narrative,Reference,Value Date,Branch\n";

    private final BatchWorld world = new BatchWorld();
    private final TransactionBatch batch = this.world.oneOff();

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void readsGlAndCustomerLines() {
        final int imported = csv(
                HEADER + "GL,GL102,DEBIT,10.50,USD,Fuel,R1,2026-12-14,Kampala\n" + "customer,000000042,credit,10.50,USD,,,,\n");

        assertThat(imported).isEqualTo(2);
        final TransactionBatchItem gl = items().get(0);
        assertThat(gl.getGlAccountId()).isEqualTo(EXPENSE);
        assertThat(gl.getOfficeId()).isEqualTo(KAMPALA);
        assertThat(gl.isDebit()).isTrue();
        assertThat(gl.getAmount()).isEqualByComparingTo("10.50");
        assertThat(gl.getNarrative()).isEqualTo("Fuel");
        assertThat(gl.getReference()).isEqualTo("R1");
        assertThat(gl.getValueDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        final TransactionBatchItem customer = items().get(1);
        assertThat(customer.getSavingsAccountId()).isEqualTo(SAVINGS);
        assertThat(customer.getNarrative()).isEqualTo("Salaries");
        assertThat(customer.getValueDate()).isEqualTo(TODAY);
        assertThat(customer.getReference()).isEqualTo(this.batch.getCode() + "2612150002");
        verify(this.world.user).validateHasPermissionTo("IMPORT_TRANSACTIONBATCHITEM");
    }

    @Test
    void readsAFileSavedByExcelAsCsv() {
        // byte order mark, unnamed trailing columns and a row that stops early
        assertThat(csv("\uFEFF" + HEADER.trim() + ",,\nGL,GL102,DEBIT,1,USD\n")).isEqualTo(1);
    }

    @Test
    void namesEveryBadRowByItsNumberInTheFileAndImportsNothing() {
        final List<ApiParameterError> errors = errors(HEADER //
                + "GL,GL102,DEBIT,1,USD,,SAME,,\n" // 2
                + "\n,,,,,,,,\n" // 3 and 4
                + "GL,GL999,DEBIT,1,USD,,,,\n" // 5
                + "LOAN,GL102,DEBIT,1,USD,,,,\n" // 6
                + "GL,GL102,DEBIT,1,USD,,SAME,,\n" // 7
                + "GL,GL104,DEBIT,1,USD,,,,\n"); // 8

        assertThat(errors).extracting(ApiParameterError::getDefaultUserMessage).satisfiesExactly(
                m -> assertThat(m).isEqualTo("Row 5 GL account GL999 was not found"), m -> assertThat(m).startsWith("Row 6 has an invalid"),
                m -> assertThat(m).startsWith("Row 7: reference SAME"), m -> assertThat(m).startsWith("Row 8: GL account GL104 must be"));
        assertThat(items()).isEmpty();
    }

    @Test
    void refusesWhatALineCannotHold() {
        this.batch.setEffectiveDate(TODAY);
        assertMessage("Row 2 is missing a required column", "GL,GL102,DEBIT,,USD,,,,");
        assertMessage("Row 2 has an invalid amount", "GL,GL102,DEBIT,ten,USD,,,,");
        assertMessage("Row 2 amount must be greater than zero", "GL,GL102,DEBIT,0,USD,,,,");
        assertMessage("Row 2 value date must be yyyy-MM-dd", "GL,GL102,DEBIT,1,USD,,,15/12/2026,");
        assertMessage("Row 2 value date cannot be after", "GL,GL102,DEBIT,1,USD,,,2026-12-16,");
        assertMessage("Row 2 branch Mbale was not found", "GL,GL102,DEBIT,1,USD,,,,Mbale");
        assertMessage("Row 2 is a customer line", "CUSTOMER,000000042,DEBIT,1,USD,,,,Kampala");
        assertMessage("Row 2 customer account 9 was not found", "CUSTOMER,9,DEBIT,1,USD,,,,");
        assertMessage("Row 2: Cross-currency lines", "CUSTOMER,000000042,DEBIT,1,UGX,,,,");
        assertMessage("Row 2: Amount can have at most", "GL,GL102,DEBIT,99999999999999,USD,,,,");
        assertMessage("Row 2: Narrative can have at most", "GL,GL102,DEBIT,1,USD," + "n".repeat(501) + ",,,");
        assertMessage("Row 2: Reference can have at most", "GL,GL102,DEBIT,1,USD,," + "r".repeat(101) + ",,");
    }

    @Test
    void refusesFilesItCannotUse() {
        assertThat(code("a.txt", stream(HEADER))).endsWith("import.type");
        assertThat(code("a.xlsx", stream("not a workbook"))).endsWith("import.unreadable");
        assertThat(code("a.csv", stream(HEADER + "GL,\"GL102"))).endsWith("import.unreadable");
        assertThat(code("a.csv", null)).endsWith("import.required");
        assertThat(code("a.csv", stream(HEADER + "GL,GL102,DEBIT,1,USD,,,,\n".repeat(6)))).endsWith("import.cap.exceeded");
    }

    @Test
    void readsAmountsOfAWorkbookAsTheyAreAndNotAsTheyLook() throws IOException {
        final int imported = xlsx(sheet -> {
            final CellStyle rounded = style(sheet, "#,##0");
            final CellStyle date = style(sheet, "dd/mm/yyyy");
            line(sheet, 1, "GL102").createCell(3).setCellValue(1234.56);
            sheet.getRow(1).getCell(3).setCellStyle(rounded);
            sheet.getRow(1).createCell(7).setCellValue(LocalDate.of(2026, 12, 14));
            sheet.getRow(1).getCell(7).setCellStyle(date);
            line(sheet, 3, "GL102").createCell(3).setCellFormula("D2*2");
            sheet.getRow(3).getCell(3).setCellValue(2469.12);
            line(sheet, 4, "GL102").createCell(3).setCellValue("7");
        });

        assertThat(imported).isEqualTo(3);
        assertThat(items()).extracting(i -> i.getAmount().toPlainString()).containsExactly("1234.56", "2469.12", "7");
        assertThat(items().get(0).getValueDate()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void readsNumericAccountNumbersInFull() {
        final PlatformApiDataValidationException refused = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> xlsx(sheet -> {
                    line(sheet, 1, "").createCell(3).setCellValue(1);
                    sheet.getRow(1).createCell(1).setCellValue(123456789012d);
                    line(sheet, 2, "").createCell(3).setCellValue(1);
                    sheet.getRow(2).createCell(1).setCellValue(42);
                    sheet.getRow(2).getCell(1).setCellStyle(style(sheet, "000000000"));
                }));

        assertThat(refused.getErrors()).extracting(ApiParameterError::getDefaultUserMessage)
                .containsExactly("Row 2 GL account 123456789012 was not found", "Row 3 GL account 000000042 was not found");
    }

    @Test
    void anEmptyWorkbookImportsNothing() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.createSheet();
            workbook.write(out);
            assertThat(this.world.imports.importFile(this.batch.getId(), "a.xlsx", new ByteArrayInputStream(out.toByteArray())).imported())
                    .isZero();
        }
    }

    private int csv(final String text) {
        return this.world.imports.importFile(this.batch.getId(), "lines.csv", stream(text)).imported();
    }

    private int xlsx(final Consumer<XSSFSheet> content) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            final XSSFSheet sheet = workbook.createSheet();
            final Row header = sheet.createRow(0);
            final String[] names = HEADER.trim().split(",");
            for (int i = 0; i < names.length; i++) {
                header.createCell(i).setCellValue(names[i]);
            }
            content.accept(sheet);
            workbook.write(out);
            return this.world.imports.importFile(this.batch.getId(), "Lines.XLSX", new ByteArrayInputStream(out.toByteArray())).imported();
        }
    }

    private static Row line(final XSSFSheet sheet, final int index, final String account) {
        final Row row = sheet.createRow(index);
        row.createCell(0).setCellValue("GL");
        row.createCell(1).setCellValue(account);
        row.createCell(2).setCellValue("DEBIT");
        row.createCell(4).setCellValue("USD");
        return row;
    }

    private static CellStyle style(final XSSFSheet sheet, final String format) {
        final CellStyle style = sheet.getWorkbook().createCellStyle();
        style.setDataFormat(sheet.getWorkbook().createDataFormat().getFormat(format));
        return style;
    }

    private void assertMessage(final String start, final String row) {
        assertThat(errors(HEADER + row + "\n")).singleElement().satisfies(e -> assertThat(e.getDefaultUserMessage()).startsWith(start));
        assertThat(items()).isEmpty();
    }

    private List<ApiParameterError> errors(final String text) {
        return catchThrowableOfType(PlatformApiDataValidationException.class, () -> csv(text)).getErrors();
    }

    private String code(final String name, final InputStream input) {
        return catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> this.world.imports.importFile(this.batch.getId(), name, input)).getErrors().get(0).getUserMessageGlobalisationCode();
    }

    private List<TransactionBatchItem> items() {
        return this.world.itemsOf(this.batch);
    }

    private static InputStream stream(final String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
