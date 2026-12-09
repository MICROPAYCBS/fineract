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

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class DatatableColumnValidationWriteServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;

    @Test
    void postgresqlUpsertUsesOnConflict() {
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.POSTGRESQL);
        final DatatableColumnValidationWriteService service = new DatatableColumnValidationWriteService(jdbcTemplate, sqlGenerator);

        service.upsertColumnValidation("dt_client", "national_code", "^[A-Z]{2}$", "UG", "two letters");

        assertTrue(capturedSql().contains("ON CONFLICT"));
    }

    @Test
    void mysqlUpsertUsesOnDuplicateKey() {
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.MYSQL);
        final DatatableColumnValidationWriteService service = new DatatableColumnValidationWriteService(jdbcTemplate, sqlGenerator);

        service.upsertColumnValidation("dt_client", "national_code", "^[A-Z]{2}$", "UG", "two letters");

        assertTrue(capturedSql().contains("ON DUPLICATE KEY UPDATE"));
    }

    private String capturedSql() {
        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(sql.capture(), any(), any(), any(), any(), any());
        return sql.getValue();
    }
}
