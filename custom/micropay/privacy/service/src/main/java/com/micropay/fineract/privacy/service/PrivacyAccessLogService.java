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
package com.micropay.fineract.privacy.service;

import com.micropay.fineract.privacy.mask.PrivacyItem;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Writes and reads m_privacy_access_log: who viewed which client's data, when, from where. A view repeated by the same
 * user for the same client, item and masking within the dedup window adds no row; reveals and exports always do.
 */
@Service
@RequiredArgsConstructor
public class PrivacyAccessLogService {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'");
    private static final int DETAIL_MAX = 500;

    private final JdbcTemplate jdbcTemplate;
    private final PrivacySettings settings;

    /** One view (or reveal, or export). Returns true when a row was written. */
    public boolean record(Long userId, Long clientId, PrivacyItem item, String detail, boolean masked, String ipAddress,
            String correlationId) {
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final String text = StringUtils.abbreviate(StringUtils.trimToNull(detail), DETAIL_MAX);
        if (!item.alwaysLogged() && settings.getDedupMinutes() > 0 && seenRecently(userId, clientId, item, text, masked, now)) {
            return false;
        }
        jdbcTemplate.update(
                "INSERT INTO m_privacy_access_log (appuser_id, client_id, item, detail, masked, viewed_on_utc, ip_address, correlation_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                userId, clientId, item.name(), text, masked, Timestamp.valueOf(now), StringUtils.abbreviate(ipAddress, 100),
                StringUtils.abbreviate(correlationId, 100));
        return true;
    }

    private boolean seenRecently(Long userId, Long clientId, PrivacyItem item, String detail, boolean masked, LocalDateTime now) {
        final Timestamp since = Timestamp.valueOf(now.minusMinutes(settings.getDedupMinutes()));
        final List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT detail FROM m_privacy_access_log WHERE appuser_id = ? AND "
                + (clientId == null ? "client_id IS NULL" : "client_id = ?") + " AND item = ? AND masked = ? AND viewed_on_utc >= ?",
                clientId == null ? new Object[] { userId, item.name(), masked, since }
                        : new Object[] { userId, clientId, item.name(), masked, since });
        return rows.stream().anyMatch(r -> Objects.equals(r.get("detail"), detail));
    }

    /** Filters for the access log; any may be null. Dates are UTC days, both inclusive. */
    public record Filter(Long clientId, Long userId, String item, LocalDate fromDate, LocalDate toDate, int offset, int limit) {
    }

    /** Newest first: {totalFilteredRecords, pageItems}. */
    public Map<String, Object> list(Filter filter) {
        final StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        final List<Object> args = new ArrayList<>();
        if (filter.clientId() != null) {
            where.append(" AND l.client_id = ?");
            args.add(filter.clientId());
        }
        if (filter.userId() != null) {
            where.append(" AND l.appuser_id = ?");
            args.add(filter.userId());
        }
        if (StringUtils.isNotBlank(filter.item())) {
            where.append(" AND l.item = ?");
            args.add(filter.item());
        }
        if (filter.fromDate() != null) {
            where.append(" AND l.viewed_on_utc >= ?");
            args.add(Timestamp.valueOf(filter.fromDate().atStartOfDay()));
        }
        if (filter.toDate() != null) {
            where.append(" AND l.viewed_on_utc < ?");
            args.add(Timestamp.valueOf(filter.toDate().plusDays(1).atStartOfDay()));
        }
        final Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_privacy_access_log l" + where, Long.class, args.toArray());
        final List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(filter.limit());
        pageArgs.add(filter.offset());
        final List<Map<String, Object>> items = jdbcTemplate.query("SELECT l.*, u.username, u.firstname AS user_firstname, "
                + "u.lastname AS user_lastname, c.display_name AS client_name, c.account_no AS client_account_no "
                + "FROM m_privacy_access_log l LEFT JOIN m_appuser u ON u.id = l.appuser_id LEFT JOIN m_client c ON c.id = l.client_id"
                + where + " ORDER BY l.viewed_on_utc DESC, l.id DESC LIMIT ? OFFSET ?", (rs, n) -> row(rs), pageArgs.toArray());
        final Map<String, Object> page = new LinkedHashMap<>();
        page.put("totalFilteredRecords", total == null ? 0 : total);
        page.put("pageItems", items);
        return page;
    }

    private static Map<String, Object> row(ResultSet rs) throws SQLException {
        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        final Timestamp viewed = rs.getTimestamp("viewed_on_utc");
        row.put("viewedAt", viewed == null ? null : ISO.format(viewed.toLocalDateTime().atOffset(ZoneOffset.UTC)));
        row.put("userId", rs.getLong("appuser_id"));
        row.put("username", rs.getString("username"));
        row.put("userDisplayName", StringUtils.trimToNull(StringUtils.defaultString(rs.getString("user_firstname")) + " "
                + StringUtils.defaultString(rs.getString("user_lastname"))));
        final long clientId = rs.getLong("client_id");
        row.put("clientId", rs.wasNull() ? null : clientId);
        row.put("clientDisplayName", rs.getString("client_name"));
        row.put("clientAccountNo", rs.getString("client_account_no"));
        row.put("item", rs.getString("item"));
        row.put("detail", rs.getString("detail"));
        row.put("masked", rs.getBoolean("masked"));
        row.put("ipAddress", rs.getString("ip_address"));
        row.put("correlationId", rs.getString("correlation_id"));
        return row;
    }
}
