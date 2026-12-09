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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableColumnValidationData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class DatatableColumnValidationReadService {

    private final JdbcTemplate jdbcTemplate;

    public List<ResultsetColumnHeaderData> enrichColumnHeaders(final String registeredTableName,
            final List<ResultsetColumnHeaderData> columnHeaders) {
        final Map<String, DatatableColumnValidationData> validations = retrieveColumnValidationsForTable(registeredTableName);
        if (validations.isEmpty()) {
            return columnHeaders;
        }
        return columnHeaders.stream().map(columnHeader -> {
            final DatatableColumnValidationData validation = validations.get(columnHeader.getColumnName());
            return validation != null ? columnHeader.withValidation(validation) : columnHeader;
        }).toList();
    }

    public Map<String, DatatableColumnValidationData> retrieveColumnValidationsForTable(final String registeredTableName) {
        final Map<String, DatatableColumnValidationData> validations = new HashMap<>();
        if (StringUtils.isBlank(registeredTableName)) {
            return validations;
        }

        final String sql = """
                SELECT column_name, validation_regex, validation_example, validation_message
                FROM x_table_column_validation
                WHERE registered_table_name = ?
                """;
        try {
            jdbcTemplate.query(sql, rs -> {
                final String columnName = rs.getString("column_name");
                final String validationRegex = rs.getString("validation_regex");
                final String validationExample = rs.getString("validation_example");
                final String validationMessage = rs.getString("validation_message");
                validations.put(columnName, new DatatableColumnValidationData(validationRegex, validationExample, validationMessage));
            }, registeredTableName);
        } catch (final DataAccessException e) {
            log.debug("Datatable column validation metadata unavailable for {}: {}", registeredTableName, e.getMessage());
        }

        return validations;
    }
}
