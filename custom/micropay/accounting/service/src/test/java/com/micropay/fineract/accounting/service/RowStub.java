/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.accounting.service;

import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.mockito.invocation.InvocationOnMock;

/**
 * One database row for testing row mappers: answers a column by name or index, is null for a column without a value,
 * and remembers which columns were read so a test can check that the query selects them.
 */
final class RowStub {

    private final Map<String, Object> values;
    private final List<String> columns = new ArrayList<>();
    private boolean lastWasNull;

    RowStub(final Map<String, Object> values) {
        this.values = values;
    }

    ResultSet resultSet() {
        return mock(ResultSet.class, this::answer);
    }

    /** The columns read so far that the query does not select. */
    List<String> columnsMissingFrom(final String sql) {
        final String select = sql.toLowerCase(Locale.ROOT);
        return this.columns.stream().filter(c -> !select.contains(" as " + c.toLowerCase(Locale.ROOT))).toList();
    }

    private Object answer(final InvocationOnMock call) {
        return switch (call.getMethod().getName()) {
            case "findColumn" -> index(call.getArgument(0));
            case "wasNull" -> this.lastWasNull;
            case "getLong" -> value(call) instanceof Number n ? n.longValue() : 0L;
            case "getInt" -> value(call) instanceof Number n ? n.intValue() : 0;
            case "getBoolean" -> Boolean.TRUE.equals(value(call));
            case "getString" -> (String) value(call);
            case "getDate" -> (Date) value(call);
            case "getTimestamp" -> (Timestamp) value(call);
            case "getBigDecimal" -> (BigDecimal) value(call);
            case "toString" -> "row " + this.values;
            default -> throw new UnsupportedOperationException(call.getMethod().getName());
        };
    }

    private int index(final String column) {
        if (!this.columns.contains(column)) {
            this.columns.add(column);
        }
        return this.columns.indexOf(column) + 1;
    }

    private Object value(final InvocationOnMock call) {
        final Object column = call.getArgument(0);
        final String name = column instanceof Integer i ? this.columns.get(i - 1) : (String) column;
        index(name);
        final Object value = this.values.get(name);
        this.lastWasNull = value == null;
        return value;
    }
}
