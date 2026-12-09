/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.dataqueries.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class ReportParameterDataTest {

    @Test
    void displayLabelUsesParameterLabelNotReportSqlName() throws Exception {
        ReportParameterData data = new ReportParameterData(1L, 5L, "branch", "OfficeIdSelectOne", "Branch");
        assertEquals("Branch", readDisplayLabel(data));
    }

    @Test
    void displayLabelUsesAsOnDateLabelNotReportSqlName() throws Exception {
        ReportParameterData data = new ReportParameterData(1L, 1009L, "date", "asOnDate", "As On Date");
        assertEquals("As On Date", readDisplayLabel(data));
    }

    @Test
    void displayLabelUsesParameterLabelWhenReportOverrideMissing() throws Exception {
        ReportParameterData data = new ReportParameterData(1L, 2L, null, "endDateSelect", "End Date");
        assertEquals("End Date", readDisplayLabel(data));
    }

    @Test
    void displayLabelUsesBranchLabelFromDatabase() throws Exception {
        ReportParameterData data = new ReportParameterData(1L, 2L, null, "OfficeIdSelectOne", "Branch");
        assertEquals("Branch", readDisplayLabel(data));
    }

    @Test
    void displayLabelFormatsParameterNameWhenLabelMissing() throws Exception {
        ReportParameterData data = new ReportParameterData(1L, 2L, null, "OfficeIdSelectOne", null);
        assertEquals("Office", readDisplayLabel(data));
    }

    @Test
    void displayLabelIgnoresNaParameterLabel() throws Exception {
        ReportParameterData data = new ReportParameterData(1L, 2L, null, "endDateSelect", "n/a");
        assertEquals("End date", readDisplayLabel(data));
    }

    private static String readDisplayLabel(final ReportParameterData data) throws Exception {
        final Field field = ReportParameterData.class.getDeclaredField("displayLabel");
        field.setAccessible(true);
        return (String) field.get(data);
    }
}
