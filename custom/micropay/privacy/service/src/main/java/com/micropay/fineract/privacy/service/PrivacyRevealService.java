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

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reveals of one client's personal data to one user for a while (REVEAL_CLIENTPII, with a reason). */
@Service
@RequiredArgsConstructor
public class PrivacyRevealService {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'");

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;
    private final FromJsonHelper fromJsonHelper;
    private final PrivacySettings settings;
    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;

    @Transactional
    public CommandProcessingResult reveal(Long clientId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String reason = validateReason(command.json());
        checkClientInScope(user, clientId);
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final LocalDateTime until = now.plusMinutes(settings.getRevealMinutes());
        final KeyHolder key = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            final var ps = connection.prepareStatement("INSERT INTO m_privacy_reveal_grant (appuser_id, client_id, reason, "
                    + "granted_on_utc, expires_on_utc) VALUES (?, ?, ?, ?, ?)", new String[] { "id" });
            ps.setLong(1, user.getId());
            ps.setLong(2, clientId);
            ps.setString(3, reason);
            ps.setTimestamp(4, Timestamp.valueOf(now));
            ps.setTimestamp(5, Timestamp.valueOf(until));
            return ps;
        }, key);
        accessLogService.record(user.getId(), clientId, PrivacyItem.REVEAL, reason, false, PrivacyRequestInfo.ipAddress(null),
                PrivacyRequestInfo.correlationId());
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("revealedUntil", iso(until));
        changes.put("revealMinutes", settings.getRevealMinutes());
        final Number id = key.getKey();
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId)
                .withEntityId(id == null ? null : id.longValue()).with(changes).build();
    }

    /**
     * What the current user may see of the client: {clientId, piiVisible, seesAll, canReveal, revealedUntil,
     * revealMinutes}.
     */
    public Map<String, Object> status(Long clientId) {
        final AppUser user = context.authenticatedUser();
        user.validateHasReadPermission("CLIENT");
        checkClientInScope(user, clientId);
        final boolean seesAll = accessService.seesAllPersonalData(user);
        final LocalDateTime until = seesAll ? null : accessService.revealedUntil(user.getId(), clientId);
        final Map<String, Object> status = new LinkedHashMap<>();
        status.put("clientId", clientId);
        status.put("piiVisible", seesAll || until != null);
        status.put("seesAll", seesAll);
        status.put("canReveal", !user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "REVEAL_CLIENTPII"));
        status.put("revealedUntil", until == null ? null : iso(until));
        status.put("revealMinutes", settings.getRevealMinutes());
        return status;
    }

    private String validateReason(String json) {
        final String body = StringUtils.isBlank(json) ? "{}" : json;
        fromJsonHelper.checkForUnsupportedParameters(new TypeToken<Map<String, Object>>() {}.getType(), body,
                Set.of(PrivacyConstants.REASON_PARAM));
        final JsonElement element = fromJsonHelper.parse(body);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("privacy.reveal");
        final String reason = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(PrivacyConstants.REASON_PARAM, element));
        validator.reset().parameter(PrivacyConstants.REASON_PARAM).value(reason).notBlank()
                .notExceedingLengthOf(PrivacyConstants.REASON_MAX_LENGTH);
        validator.throwValidationErrors();
        return reason;
    }

    /** The client exists and is in the user's office or one below it. */
    private void checkClientInScope(AppUser user, Long clientId) {
        final String hierarchy = user.getOffice() == null ? "." : user.getOffice().getHierarchy();
        final List<Long> found = jdbcTemplate.queryForList(
                "SELECT c.id FROM m_client c JOIN m_office o ON o.id = c.office_id " + "WHERE c.id = ? AND o.hierarchy LIKE ?", Long.class,
                clientId, (hierarchy == null ? "." : hierarchy) + "%");
        if (found.isEmpty()) {
            throw new ClientNotFoundException(clientId);
        }
    }

    static String iso(LocalDateTime utc) {
        return ISO.format(utc.atOffset(ZoneOffset.UTC));
    }
}
