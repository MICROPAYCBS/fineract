/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. Licensed under the Apache License, Version 2.0.
 */
package org.apache.fineract.transactionbatch.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.transactionbatch.domain.TransactionBatchFrequency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransactionBatchValidatorTest {

    private static final String DATES = "\"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"";

    private final TransactionBatchValidator validator = new TransactionBatchValidator(new FromJsonHelper());

    private static Set<String> failedParameters(final PlatformApiDataValidationException ex) {
        return ex.getErrors().stream().map(ApiParameterError::getParameterName).collect(Collectors.toSet());
    }

    private static List<String> failedCodes(final PlatformApiDataValidationException ex) {
        return ex.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList();
    }

    private static String repeat(final int length) {
        return "x".repeat(length);
    }

    // ---- header ----

    @ParameterizedTest
    @ValueSource(strings = { "", "   " })
    void blankHeaderIsInvalidJson(final String json) {
        assertThrows(InvalidJsonException.class, () -> this.validator.parseHeader(json));
    }

    @Test
    void oneOffHeaderIsTrimmedAndHasNoSchedule() {
        final TransactionBatchValidator.Header header = this.validator.parseHeader("""
                {"description": "  November salaries  ", "recurring": false}
                """);

        assertEquals("November salaries", header.description());
        assertFalse(header.recurring());
        assertNull(header.effectiveDate());
        assertNull(header.frequencyNumber());
        assertNull(header.frequencyUnit());
        assertNull(header.nextPostingDate());
        assertNull(header.expiryDate());
    }

    @Test
    void oneOffHeaderIgnoresScheduleFields() {
        final TransactionBatchValidator.Header header = this.validator.parseHeader("""
                {"description": "Fees", "recurring": false, "frequencyNumber": 0, "frequencyUnit": "FORTNIGHTS", %s}
                """.formatted(DATES));

        assertNull(header.frequencyNumber());
        assertNull(header.frequencyUnit());
    }

    @Test
    void headerReadsEffectiveDate() {
        final TransactionBatchValidator.Header header = this.validator.parseHeader("""
                {"description": "Fees", "recurring": false, "effectiveDate": "2026-12-01", %s}
                """.formatted(DATES));

        assertEquals(LocalDate.of(2026, 12, 1), header.effectiveDate());
    }

    @Test
    void headerAcceptsAnExplicitNullEffectiveDate() {
        final TransactionBatchValidator.Header header = this.validator.parseHeader("""
                {"description": "Fees", "recurring": false, "effectiveDate": null}
                """);

        assertNull(header.effectiveDate());
    }

    @Test
    void headerRequiresDescriptionAndRecurring() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseHeader("{}"));

        assertEquals(Set.of("description", "recurring"), failedParameters(ex));
    }

    @Test
    void headerRejectsADescriptionOver500Characters() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseHeader("{\"description\": \"" + repeat(501) + "\", \"recurring\": false}"));

        assertEquals(Set.of("description"), failedParameters(ex));
    }

    @Test
    void headerAcceptsADescriptionOfExactly500Characters() {
        final TransactionBatchValidator.Header header = this.validator
                .parseHeader("{\"description\": \"" + repeat(500) + "\", \"recurring\": false}");

        assertEquals(500, header.description().length());
    }

    @Test
    void recurringHeaderReadsTheSchedule() {
        final TransactionBatchValidator.Header header = this.validator.parseHeader("""
                {"description": "Rent", "recurring": true, "frequencyNumber": 1, "frequencyUnit": "months",
                 "nextPostingDate": "2027-01-01", "expiryDate": "2027-12-01", %s}
                """.formatted(DATES));

        assertTrue(header.recurring());
        assertEquals(1, header.frequencyNumber());
        assertEquals(TransactionBatchFrequency.MONTHS, header.frequencyUnit());
        assertEquals(LocalDate.of(2027, 1, 1), header.nextPostingDate());
        assertEquals(LocalDate.of(2027, 12, 1), header.expiryDate());
    }

    @Test
    void recurringHeaderRequiresTheWholeSchedule() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseHeader("{\"description\": \"Rent\", \"recurring\": true}"));

        assertEquals(Set.of("frequencyNumber", "frequencyUnit", "nextPostingDate", "expiryDate"), failedParameters(ex));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void recurringHeaderRejectsANonPositiveFrequency(final int frequencyNumber) {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseHeader("""
                        {"description": "Rent", "recurring": true, "frequencyNumber": %d, "frequencyUnit": "MONTHS",
                         "nextPostingDate": "2027-01-01", "expiryDate": "2027-12-01", %s}
                        """.formatted(frequencyNumber, DATES)));

        assertEquals(Set.of("frequencyNumber"), failedParameters(ex));
    }

    @Test
    void recurringHeaderRejectsAnUnknownFrequencyUnit() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseHeader("""
                        {"description": "Rent", "recurring": true, "frequencyNumber": 2, "frequencyUnit": "FORTNIGHTS",
                         "nextPostingDate": "2027-01-01", "expiryDate": "2027-12-01", %s}
                        """.formatted(DATES)));

        assertEquals(Set.of("frequencyUnit"), failedParameters(ex));
        assertTrue(failedCodes(ex).get(0).endsWith("frequencyUnit.invalid"), failedCodes(ex).toString());
    }

    @Test
    void recurringHeaderRejectsAnExpiryBeforeTheNextPosting() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseHeader("""
                        {"description": "Rent", "recurring": true, "frequencyNumber": 1, "frequencyUnit": "MONTHS",
                         "nextPostingDate": "2027-01-01", "expiryDate": "2026-12-31", %s}
                        """.formatted(DATES)));

        assertEquals(Set.of("expiryDate"), failedParameters(ex));
        assertTrue(failedCodes(ex).get(0).endsWith("expiryDate.before.next.posting.date"), failedCodes(ex).toString());
    }

    @Test
    void recurringHeaderAllowsExpiryOnTheNextPostingDate() {
        final TransactionBatchValidator.Header header = this.validator.parseHeader("""
                {"description": "Rent", "recurring": true, "frequencyNumber": 1, "frequencyUnit": "DAYS",
                 "nextPostingDate": "2027-01-01", "expiryDate": "2027-01-01", %s}
                """.formatted(DATES));

        assertEquals(header.nextPostingDate(), header.expiryDate());
    }

    // ---- item ----

    private static String item(final String extra) {
        return """
                {"accountType": "GL", "glAccountId": 10, "side": "DEBIT", "currencyCode": "UGX", "amount": "1500.50", %s%s}
                """.formatted(DATES, extra.isEmpty() ? "" : ", " + extra);
    }

    @Test
    void itemReadsAllFields() {
        final TransactionBatchValidator.ItemFields fields = this.validator.parseItem(item("""
                "savingsAccountId": 42, "officeId": 3, "narrative": "  Rent  ", "reference": " INV-7 ", "valueDate": "2026-12-20"
                """));

        assertEquals("GL", fields.accountType());
        assertEquals(10L, fields.glAccountId());
        assertEquals(42L, fields.savingsAccountId());
        assertEquals(3L, fields.officeId());
        assertEquals("DEBIT", fields.side());
        assertEquals("UGX", fields.currencyCode());
        assertEquals(0, new BigDecimal("1500.50").compareTo(fields.amount()));
        assertEquals("Rent", fields.narrative());
        assertEquals("INV-7", fields.reference());
        assertEquals(LocalDate.of(2026, 12, 20), fields.valueDate());
    }

    @Test
    void itemLeavesOptionalFieldsNullWhenAbsent() {
        final TransactionBatchValidator.ItemFields fields = this.validator.parseItem(item(""));

        assertNull(fields.savingsAccountId());
        assertNull(fields.officeId());
        assertNull(fields.narrative());
        assertNull(fields.reference());
        assertNull(fields.valueDate());
    }

    @Test
    void itemTurnsBlankNarrativeAndReferenceIntoNull() {
        final TransactionBatchValidator.ItemFields fields = this.validator
                .parseItem(item("\"narrative\": \"   \", \"reference\": \"  \", \"valueDate\": null"));

        assertNull(fields.narrative());
        assertNull(fields.reference());
        assertNull(fields.valueDate());
    }

    @Test
    void itemRequiresAccountTypeSideCurrencyAndAmount() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseItem("{\"locale\": \"en\"}"));

        assertEquals(Set.of("accountType", "side", "currencyCode", "amount"), failedParameters(ex));
    }

    @Test
    void itemRejectsACurrencyCodeLongerThanThree() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseItem(item("").replace("\"UGX\"", "\"UGXX\"")));

        assertEquals(Set.of("currencyCode"), failedParameters(ex));
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-5" })
    void itemRejectsANonPositiveAmount(final String amount) {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseItem(item("").replace("\"1500.50\"", "\"" + amount + "\"")));

        assertEquals(Set.of("amount"), failedParameters(ex));
    }

    @Test
    void itemRejectsANonPositiveOfficeId() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseItem(item("\"officeId\": 0")));

        assertEquals(Set.of("officeId"), failedParameters(ex));
    }

    @Test
    void itemRejectsANarrativeOver500Characters() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseItem(item("\"narrative\": \"" + repeat(501) + "\"")));

        assertEquals(Set.of("narrative"), failedParameters(ex));
    }

    @Test
    void itemRejectsAReferenceOver100Characters() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseItem(item("\"reference\": \"" + repeat(101) + "\"")));

        assertEquals(Set.of("reference"), failedParameters(ex));
    }

    @Test
    void blankItemIsInvalidJson() {
        assertThrows(InvalidJsonException.class, () -> this.validator.parseItem(" "));
    }

    // ---- settings ----

    @Test
    void settingsReadEveryCurrency() {
        final TransactionBatchValidator.Settings settings = this.validator.parseSettings("""
                {"codePrefix": " TB ", "importRowCap": 500, "currencies": [
                  {"currencyCode": "UGX", "clearingGlAccountId": 11, "suspenseGlAccountId": 12},
                  {"currencyCode": "USD", "clearingGlAccountId": 21, "suspenseGlAccountId": 22}]}
                """);

        assertEquals("TB", settings.codePrefix());
        assertEquals(500, settings.importRowCap());
        assertEquals(List.of(new TransactionBatchValidator.CurrencySetting("UGX", 11L, 12L),
                new TransactionBatchValidator.CurrencySetting("USD", 21L, 22L)), settings.currencies());
    }

    @Test
    void settingsRequireACurrenciesArray() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseSettings("{\"codePrefix\": \"TB\", \"importRowCap\": 500}"));

        assertEquals(Set.of("currencies"), failedParameters(ex));
    }

    @Test
    void settingsRejectCurrenciesThatAreNotAnArray() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseSettings("{\"codePrefix\": \"TB\", \"importRowCap\": 500, \"currencies\": \"UGX\"}"));

        assertEquals(Set.of("currencies"), failedParameters(ex));
    }

    @Test
    void settingsRejectTheSameClearingAndSuspenseAccount() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseSettings("""
                        {"codePrefix": "TB", "importRowCap": 500, "currencies": [
                          {"currencyCode": "UGX", "clearingGlAccountId": 11, "suspenseGlAccountId": 11}]}
                        """));

        assertEquals(Set.of("suspenseGlAccountId"), failedParameters(ex));
        assertTrue(failedCodes(ex).get(0).endsWith("suspenseGlAccountId.same.as.clearing"), failedCodes(ex).toString());
    }

    @Test
    void settingsRequireBothGlAccountsAndTheCurrencyOnEachRow() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseSettings("""
                        {"codePrefix": "TB", "importRowCap": 500, "currencies": [{}]}
                        """));

        assertEquals(Set.of("currencyCode", "clearingGlAccountId", "suspenseGlAccountId"), failedParameters(ex));
    }

    @Test
    void settingsRejectNonPositiveGlAccounts() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseSettings("""
                        {"codePrefix": "TB", "importRowCap": 500, "currencies": [
                          {"currencyCode": "UGX", "clearingGlAccountId": 0, "suspenseGlAccountId": -1}]}
                        """));

        assertEquals(Set.of("clearingGlAccountId", "suspenseGlAccountId"), failedParameters(ex));
    }

    @Test
    void settingsRejectALongPrefixAndANonPositiveRowCap() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.validator.parseSettings("""
                        {"codePrefix": "ABCDEFGHIJK", "importRowCap": 0, "currencies": []}
                        """));

        assertEquals(Set.of("codePrefix", "importRowCap"), failedParameters(ex));
    }

    @Test
    void blankSettingsAreInvalidJson() {
        assertThrows(InvalidJsonException.class, () -> this.validator.parseSettings(null));
    }
}
