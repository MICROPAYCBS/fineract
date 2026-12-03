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

import com.micropay.fineract.privacy.PrivacyConstants;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Decides who sees clients' personal data in full: users with READ_CLIENTPII (or ALL_FUNCTIONS), and users with an
 * unexpired reveal of that client.
 */
@Service
@RequiredArgsConstructor
public class PrivacyAccessService {

    private final JdbcTemplate jdbcTemplate;

    /** True when the user sees every client's personal data. ALL_FUNCTIONS_READ alone is not enough. */
    public boolean seesAllPersonalData(AppUser user) {
        return user != null && !user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", PrivacyConstants.READ_CLIENTPII);
    }

    /** When the user's reveal of the client ends, or null when there is none in force. */
    public LocalDateTime revealedUntil(Long userId, Long clientId) {
        if (userId == null || clientId == null) {
            return null;
        }
        final List<Timestamp> until = jdbcTemplate.queryForList(
                "SELECT MAX(expires_on_utc) FROM m_privacy_reveal_grant WHERE appuser_id = ? AND client_id = ? AND expires_on_utc > ?",
                Timestamp.class, userId, clientId, Timestamp.valueOf(DateUtils.getAuditLocalDateTime()));
        return until.isEmpty() || until.get(0) == null ? null : until.get(0).toLocalDateTime();
    }

    /** Of the clients, those the user has an unexpired reveal of. */
    public Set<Long> revealedClients(Long userId, Collection<Long> clientIds) {
        if (userId == null || clientIds == null || clientIds.isEmpty()) {
            return Set.of();
        }
        final List<Long> ids = clientIds.stream().distinct().limit(1000).collect(Collectors.toList());
        final String in = ids.stream().map(id -> "?").collect(Collectors.joining(","));
        final Object[] args = new Object[ids.size() + 2];
        args[0] = userId;
        args[1] = Timestamp.valueOf(DateUtils.getAuditLocalDateTime());
        for (int i = 0; i < ids.size(); i++) {
            args[i + 2] = ids.get(i);
        }
        return new HashSet<>(jdbcTemplate.queryForList("SELECT DISTINCT client_id FROM m_privacy_reveal_grant WHERE appuser_id = ? "
                + "AND expires_on_utc > ? AND client_id IN (" + in + ")", Long.class, args));
    }

    /** True when the user sees this client's personal data in full. */
    public boolean seesClient(AppUser user, Long clientId) {
        return seesAllPersonalData(user) || (user != null && revealedUntil(user.getId(), clientId) != null);
    }

    /** Refuses (client not found) a client that does not exist or is outside the user's office and those below it. */
    public void requireClientInScope(AppUser user, Long clientId) {
        final String hierarchy = user == null || user.getOffice() == null ? null : user.getOffice().getHierarchy();
        final List<Long> found = jdbcTemplate.queryForList(
                "SELECT c.id FROM m_client c JOIN m_office o ON o.id = c.office_id WHERE c.id = ? AND o.hierarchy LIKE ?", Long.class,
                clientId, (hierarchy == null ? "." : hierarchy) + "%");
        if (found.isEmpty()) {
            throw new ClientNotFoundException(clientId);
        }
    }

    /** The client of a client identifier, or null. */
    public Long clientOfIdentifier(Long identifierId) {
        final List<Long> ids = jdbcTemplate.queryForList("SELECT client_id FROM m_client_identifier WHERE id = ?", Long.class,
                identifierId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** True when the data table holds client data (registered against m_client). */
    public boolean isClientDatatable(String datatable) {
        final List<String> tables = jdbcTemplate.queryForList(
                "SELECT application_table_name FROM x_registered_table WHERE registered_table_name = ?", String.class, datatable);
        return !tables.isEmpty() && "m_client".equalsIgnoreCase(tables.get(0));
    }
}
