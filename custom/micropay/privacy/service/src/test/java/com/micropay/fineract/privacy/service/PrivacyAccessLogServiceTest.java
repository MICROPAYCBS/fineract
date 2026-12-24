/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService.Filter;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** What is written to the privacy access log, which repeated views are left out, and how the log is filtered. */
@ExtendWith(MockitoExtension.class)
class PrivacyAccessLogServiceTest {

    private static final long CLIENT_ID = 21L;
    private static final long USER_ID = 7L;
    private static final String SEEN = "SELECT detail FROM m_privacy_access_log";
    private static final String INSERT = "INSERT INTO m_privacy_access_log";

    @Mock
    private JdbcTemplate jdbcTemplate;

    private PrivacyAccessLogService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        this.service = service(15);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private PrivacyAccessLogService service(final int dedupMinutes) {
        return new PrivacyAccessLogService(this.jdbcTemplate, new PrivacySettings(true, 15, dedupMinutes, "", ".*", "", "", 10));
    }

    /** The detail of the user's one earlier view within the window. */
    private void seen(final String detail) {
        final Map<String, Object> row = new HashMap<>();
        row.put("detail", detail);
        lenient().when(this.jdbcTemplate.queryForList(contains(SEEN), any(Object[].class))).thenReturn(List.of(row));
    }

    private Object[] inserted() {
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).update(contains(INSERT), args.capture());
        return args.getValue();
    }

    @Test
    void aFirstViewIsWritten() {
        assertThat(this.service.record(USER_ID, CLIENT_ID, PrivacyItem.PROFILE, " ", true, "10.0.0.5", "abc")).isTrue();

        final Object[] args = inserted();
        assertThat(args).startsWith(USER_ID, CLIENT_ID, "PROFILE", null, true).endsWith("10.0.0.5", "abc");
    }

    @Test
    void theSameViewWithinTheWindowIsNotWrittenAgain() {
        seen(null);

        assertThat(this.service.record(USER_ID, CLIENT_ID, PrivacyItem.PROFILE, null, true, null, null)).isFalse();

        verify(this.jdbcTemplate, never()).update(anyString(), any(Object[].class));
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForList(contains(SEEN), args.capture());
        assertThat(args.getValue()).startsWith(USER_ID, CLIENT_ID, "PROFILE", true).hasSize(5);
    }

    @Test
    void aViewWithAnotherDetailIsWritten() {
        seen("Extra details");

        assertThat(this.service.record(USER_ID, CLIENT_ID, PrivacyItem.DATATABLE, "Next of kin", false, null, null)).isTrue();
    }

    @Test
    void aViewOfNoOneClientIsComparedWithOthersOfNoOneClient() {
        seen("Client Listing");

        assertThat(this.service.record(USER_ID, null, PrivacyItem.PII_REPORT, "Client Listing", false, null, null)).isFalse();

        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForList(contains("client_id IS NULL"), args.capture());
        assertThat(args.getValue()).startsWith(USER_ID, "PII_REPORT", false).hasSize(4);
    }

    @ParameterizedTest
    @EnumSource(value = PrivacyItem.class, names = { "REVEAL", "EXPORT", "ERASURE" })
    void revealsExportsAndErasuresAreWrittenEveryTime(final PrivacyItem item) {
        seen("Customer asked");

        assertThat(this.service.record(USER_ID, CLIENT_ID, item, "Customer asked", false, null, null)).isTrue();

        assertThat(inserted()[2]).isEqualTo(item.name());
    }

    @Test
    void withNoWindowEveryViewIsWritten() {
        seen(null);

        assertThat(service(0).record(USER_ID, CLIENT_ID, PrivacyItem.PROFILE, null, true, null, null)).isTrue();
    }

    @Test
    void longTextIsShortenedToFitItsColumn() {
        this.service.record(USER_ID, CLIENT_ID, PrivacyItem.EXPORT, "d".repeat(600), false, "i".repeat(150), "c".repeat(150));

        final Object[] args = inserted();
        assertThat((String) args[3]).hasSize(500);
        assertThat((String) args[6]).hasSize(100);
        assertThat((String) args[7]).hasSize(100);
    }

    @Test
    void allFiltersApplyToTheCountAndThePage() {
        when(this.jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(3L);

        final Map<String, Object> page = this.service
                .list(new Filter(CLIENT_ID, USER_ID, "REVEAL", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 23), 100, 50));

        assertThat(page).containsEntry("totalFilteredRecords", 3L).containsEntry("pageItems", List.of());
        final String where = " WHERE 1 = 1 AND l.client_id = ? AND l.appuser_id = ? AND l.item = ? AND l.viewed_on_utc >= ? AND l.viewed_on_utc < ?";
        // The last day is included: up to the start of the day after it.
        final Object[] filters = { CLIENT_ID, USER_ID, "REVEAL", Timestamp.valueOf("2026-12-01 00:00:00"),
                Timestamp.valueOf("2026-12-24 00:00:00") };
        final ArgumentCaptor<Object[]> count = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForObject(contains(where), eq(Long.class), count.capture());
        assertThat(count.getValue()).containsExactly(filters);
        final ArgumentCaptor<Object[]> rows = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).query(contains(where + " ORDER BY l.viewed_on_utc DESC, l.id DESC LIMIT ? OFFSET ?"),
                ArgumentMatchers.<RowMapper<Map<String, Object>>>any(), rows.capture());
        assertThat(rows.getValue()).startsWith(filters).endsWith(50, 100).hasSize(7);
    }

    @Test
    void withoutFiltersOnlyThePageIsBound() {
        final Map<String, Object> page = this.service.list(new Filter(null, null, " ", null, null, 0, 50));

        assertThat(page.get("totalFilteredRecords")).hasToString("0");
        verify(this.jdbcTemplate).query(contains(" WHERE 1 = 1 ORDER BY"), ArgumentMatchers.<RowMapper<Map<String, Object>>>any(),
                eq((Object) 50), eq((Object) 0));
    }

    @Test
    void aRowNamesTheUserAndTheClient() throws SQLException {
        this.service.list(new Filter(null, null, null, null, null, 0, 50));
        final ArgumentCaptor<RowMapper<Map<String, Object>>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(anyString(), mapper.capture(), any(Object[].class));
        final ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(1L);
        when(rs.getLong("appuser_id")).thenReturn(USER_ID);
        when(rs.getLong("client_id")).thenReturn(CLIENT_ID, 0L);
        when(rs.wasNull()).thenReturn(false, true);
        lenient().when(rs.getString(anyString())).thenReturn(null);
        when(rs.getString("user_firstname")).thenReturn("Jane", (String) null);
        when(rs.getString("user_lastname")).thenReturn("Teller", (String) null);
        when(rs.getTimestamp("viewed_on_utc")).thenReturn(Timestamp.valueOf("2026-12-23 10:05:00"), (Timestamp) null);

        assertThat(mapper.getValue().mapRow(rs, 0)).containsEntry("userId", USER_ID).containsEntry("userDisplayName", "Jane Teller")
                .containsEntry("clientId", CLIENT_ID).containsEntry("viewedAt", "2026-12-23T10:05:00Z");
        assertThat(mapper.getValue().mapRow(rs, 1)).containsEntry("userDisplayName", null).containsEntry("clientId", null)
                .containsEntry("viewedAt", null);
    }
}
