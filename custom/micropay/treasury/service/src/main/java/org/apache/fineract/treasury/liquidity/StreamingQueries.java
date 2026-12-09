/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

import java.sql.PreparedStatement;
import java.util.List;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.PreparedStatementCreatorFactory;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.RowMapperResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterUtils;
import org.springframework.jdbc.core.namedparam.ParsedSql;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

/**
 * Queries over large tables (loan schedules, savings and deposit accounts, journal entries) read in batches of
 * {@link #FETCH_SIZE} rows instead of the whole result at once, without changing the shared template. PostgreSQL only
 * honours a fetch size inside a transaction, as the treasury jobs and API calls are.
 */
public final class StreamingQueries {

    public static final int FETCH_SIZE = 1000;

    private StreamingQueries() {}

    public static void query(final NamedParameterJdbcTemplate template, final String sql, final SqlParameterSource params,
            final RowCallbackHandler handler) {
        template.getJdbcOperations().query(creator(sql, params), handler);
    }

    public static <T> List<T> query(final NamedParameterJdbcTemplate template, final String sql, final SqlParameterSource params,
            final RowMapper<T> mapper) {
        return template.getJdbcOperations().query(creator(sql, params), new RowMapperResultSetExtractor<>(mapper));
    }

    static PreparedStatementCreator creator(final String sql, final SqlParameterSource params) {
        final ParsedSql parsed = NamedParameterUtils.parseSqlStatement(sql);
        final PreparedStatementCreator creator = new PreparedStatementCreatorFactory(
                NamedParameterUtils.substituteNamedParameters(parsed, params), NamedParameterUtils.buildSqlParameterList(parsed, params))
                .newPreparedStatementCreator(NamedParameterUtils.buildValueArray(parsed, params, null));
        return connection -> {
            final PreparedStatement statement = creator.createPreparedStatement(connection);
            statement.setFetchSize(FETCH_SIZE);
            return statement;
        };
    }
}
