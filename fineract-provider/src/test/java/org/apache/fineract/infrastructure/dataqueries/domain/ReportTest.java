/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.dataqueries.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.dataqueries.data.ReportDataValidator;
import org.junit.jupiter.api.Test;

class ReportTest {

    private static final List<String> TYPES = List.of("Table", "Chart", "SMS");

    @Test
    void smsReportWithSqlAndNonTriggeredSubTypeIsValid() {
        assertDoesNotThrow(() -> report("SMS", "NonTriggered", "SELECT 1"));
    }

    @Test
    void smsReportRequiresASubType() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> report("SMS", null, "SELECT 1"));
        assertTrue(ex.getErrors().stream().anyMatch(error -> "reportSubType".equals(error.getParameterName())));
    }

    @Test
    void smsReportRejectsChartSubType() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> report("SMS", "Bar", "SELECT 1"));
        assertTrue(ex.getErrors().stream().anyMatch(error -> "reportSubType".equals(error.getParameterName())));
    }

    @Test
    void smsReportRequiresSql() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> report("SMS", "Triggered", null));
        assertTrue(ex.getErrors().stream().anyMatch(error -> "reportSql".equals(error.getParameterName())));
    }

    @Test
    void tableReportStillRejectsASubType() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> report("Table", "Triggered", "SELECT 1"));
        assertTrue(ex.getErrors().stream().anyMatch(error -> "reportSubType".equals(error.getParameterName())));
    }

    private static Report report(final String type, final String subType, final String sql) {
        // Upstream moved request validation out of Report into ReportDataValidator (FINERACT-3171).
        final Report report = new Report("Clients due", type, subType, "Client", null, true, sql);
        ReportDataValidator.validate(report, TYPES);
        return report;
    }
}
