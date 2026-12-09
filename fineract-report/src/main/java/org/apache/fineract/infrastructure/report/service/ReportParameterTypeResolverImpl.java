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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.report.service;

import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnMissingBean(value = ReportParameterTypeResolver.class, ignored = ReportParameterTypeResolverImpl.class)
public final class ReportParameterTypeResolverImpl implements ReportParameterTypeResolver {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseTypeResolver databaseTypeResolver;

    private static final String PARAM_LOOKUP_SQL_SUFFIX = """
            FROM stretchy_report_parameter srp
            JOIN stretchy_parameter sp ON sp.id = srp.parameter_id
            WHERE srp.report_id = (SELECT id FROM stretchy_report WHERE report_name = ?)
            """;

    public ReportParameterTypeResolverImpl(JdbcTemplate jdbcTemplate, DatabaseTypeResolver databaseTypeResolver) {
        this.jdbcTemplate = jdbcTemplate;
        this.databaseTypeResolver = databaseTypeResolver;
    }

    private String getQuotedColumnName(String columnName) {
        return databaseTypeResolver.isPostgreSQL() ? "\"" + columnName + "\"" : columnName;
    }

    @Override
    public Map<String, String> loadParamFormatTypes(String reportName) {
        final Map<String, String> formatTypes = new HashMap<>();
        final String quotedColumnName = getQuotedColumnName("parameter_FormatType");
        final String sql = "SELECT sp.parameter_variable, sp." + quotedColumnName + " AS format_type " + PARAM_LOOKUP_SQL_SUFFIX;
        final SqlRowSet rs = jdbcTemplate.queryForRowSet(sql, reportName);
        while (rs.next()) {
            formatTypes.put(rs.getString("parameter_variable"), rs.getString("format_type"));
        }
        return formatTypes;
    }

    @Override
    public Map<String, String> loadParamDefaults(String reportName) {
        final Map<String, String> defaults = new HashMap<>();
        final String sql = "SELECT sp.parameter_variable, sp.parameter_default " + PARAM_LOOKUP_SQL_SUFFIX;
        final SqlRowSet rs = jdbcTemplate.queryForRowSet(sql, reportName);
        while (rs.next()) {
            defaults.put(rs.getString("parameter_variable"), rs.getString("parameter_default"));
        }
        return defaults;
    }
}
