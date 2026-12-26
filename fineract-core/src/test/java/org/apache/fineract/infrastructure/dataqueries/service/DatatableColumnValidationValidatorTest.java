/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.junit.jupiter.api.Test;

class DatatableColumnValidationValidatorTest {

    @Test
    void valueThatIsTooLongNamesTheColumn() {
        final ResultsetColumnHeaderData header = ResultsetColumnHeaderData.detailed("national_code", "VARCHAR", 2L, true, false, List.of(),
                null, false, false, DatabaseType.MYSQL);

        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> DatatableColumnValidationValidator.validateStringValue(header, "ABCD"));

        assertEquals("national_code", ex.getErrors().get(0).getParameterName());
        assertEquals("validation.msg.datatable.column.exceeds.max.length", ex.getErrors().get(0).getUserMessageGlobalisationCode());
    }

    /** PostgreSQL has no length for a text column, and it is read as 0. */
    @Test
    void aColumnWithoutALengthTakesAnyText() {
        final ResultsetColumnHeaderData header = ResultsetColumnHeaderData.detailed("remarks", "TEXT", 0L, true, false, List.of(), null,
                false, false, DatabaseType.POSTGRESQL);

        assertDoesNotThrow(() -> DatatableColumnValidationValidator.validateStringValue(header, "ABCD"));
    }
}
