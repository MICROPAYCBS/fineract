/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.jdbc.core.RowMapper;

/** Mocked repositories that keep what is saved in a list, and what the service tests around them share. */
final class StoredEntities {

    private StoredEntities() {}

    /** Saves, finds by id and deletes against the list returned; ids run from 1. */
    static <T extends AbstractPersistableCustom<Long>> List<T> keep(final JpaRepository<T, Long> repository) {
        final List<T> stored = new ArrayList<>();
        final long[] lastId = { 0 };
        final org.mockito.stubbing.Answer<T> save = call -> {
            final T entity = call.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(++lastId[0]);
                stored.add(entity);
            }
            return entity;
        };
        when(repository.save(any())).thenAnswer(save);
        when(repository.saveAndFlush(any())).thenAnswer(save);
        when(repository.findById(any())).thenAnswer(call -> stored.stream().filter(e -> e.getId().equals(call.getArgument(0))).findFirst());
        when(repository.existsById(any())).thenAnswer(call -> stored.stream().anyMatch(e -> e.getId().equals(call.getArgument(0))));
        doAnswer(call -> stored.remove(call.<T>getArgument(0))).when(repository).delete(any());
        return stored;
    }

    /** A tenant whose business date is {@link LimitFixtures#AS_OF}. */
    static void setTenant() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LimitFixtures.AS_OF)));
    }

    static void assertRefused(final String code, final ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury." + code));
    }

    /** What a query gives when the database holds these rows, each a map from column name to value. */
    static <T> List<T> rows(final List<Map<String, Object>> rows, final RowMapper<T> mapper) throws SQLException {
        final List<T> mapped = new ArrayList<>();
        for (final Map<String, Object> row : rows) {
            mapped.add(mapper.mapRow(resultSet(row), mapped.size()));
        }
        return mapped;
    }

    /**
     * The columns of one row; a column read by index is the one last found by name, and {@code wasNull} answers for the
     * last read.
     */
    private static ResultSet resultSet(final Map<String, Object> row) {
        final Object[] last = { null };
        final String[] found = { null };
        return mock(ResultSet.class, call -> {
            if ("wasNull".equals(call.getMethod().getName())) {
                return last[0] == null;
            }
            if ("findColumn".equals(call.getMethod().getName())) {
                found[0] = call.getArgument(0);
                return 1;
            }
            final Object value = row.get(call.getArgument(0) instanceof String name ? name : found[0]);
            last[0] = value;
            return switch (call.getMethod().getName()) {
                case "getLong" -> value == null ? 0L : value;
                case "getInt" -> value == null ? 0 : value;
                case "getBoolean" -> value != null && (boolean) value;
                case "getDate" -> value == null ? null : Date.valueOf((LocalDate) value);
                default -> value;
            };
        });
    }
}
