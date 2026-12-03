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
package org.apache.fineract.fraud.blacklist.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.blacklist.data.BlacklistCategoryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.fraud.blacklist.exception.BlacklistCategoryNotFoundException;
import org.apache.fineract.fraud.blacklist.exception.BlacklistEntryNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds, changes and removes client blacklist entries and their categories. The user who processes a create (the
 * checker, when maker-checker is on) is recorded as the approver when linked to a staff member. Every change brings the
 * entry's savings account blocks up to date.
 */
@Service
@RequiredArgsConstructor
public class BlacklistWriteService {

    private final PlatformSecurityContext context;
    private final BlacklistDataValidator validator;
    private final BlacklistRepository repository;
    private final BlacklistEffectService effectService;

    @Transactional
    public CommandProcessingResult createEntry(Long clientId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final String customerName = repository.findClientDisplayName(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));
        final BlacklistEntryValues values = validator.validateEntry(command.json(), null, today);

        final Long entryId = repository.insert(clientId, customerName, values, today, statusFor(values, today), user.getStaffId(), today,
                user.getId(), now());
        final BlacklistEntryData entry = load(clientId, entryId, today);
        effectService.sync(entry, today);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", entry.getStatus());
        changes.put("inForce", entry.isInForce());
        return result(command, clientId, entryId).with(changes).build();
    }

    @Transactional
    public CommandProcessingResult updateEntry(Long clientId, Long entryId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final BlacklistEntryData current = load(clientId, entryId, today);
        if (!current.getStatus().isOpen()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.blacklist.removed",
                    "Blacklist entry " + entryId + " has been removed and cannot be changed", entryId);
        }
        final BlacklistEntryValues values = validator.validateEntry(command.json(), current, today);
        // moving the review date forward is how a review is recorded: the entry becomes active again
        final BlacklistStatus status = statusFor(values, today);
        repository.update(entryId, values, status, user.getId(), now());
        final BlacklistEntryData entry = load(clientId, entryId, today);
        effectService.sync(entry, today);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", entry.getStatus());
        changes.put("inForce", entry.isInForce());
        return result(command, clientId, entryId).with(changes).build();
    }

    @Transactional
    public CommandProcessingResult removeEntry(Long clientId, Long entryId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final LocalDate today = DateUtils.getBusinessLocalDate();
        validator.validateRemove(command.json());
        final BlacklistEntryData current = load(clientId, entryId, today);
        if (!current.getStatus().isOpen()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.blacklist.already.removed",
                    "Blacklist entry " + entryId + " is already removed", entryId);
        }
        repository.updateStatus(entryId, BlacklistStatus.REMOVED, user.getId(), now());
        effectService.liftAll(entryId, today);
        return result(command, clientId, entryId).with(Map.of("status", BlacklistStatus.REMOVED)).build();
    }

    @Transactional
    public CommandProcessingResult createCategory(JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final BlacklistCategoryData category = validator.validateCategory(command.json(), null);
        final Long id = repository.insertCategory(category, user.getId(), now());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(id).build();
    }

    @Transactional
    public CommandProcessingResult updateCategory(Long categoryId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final BlacklistCategoryData current = repository.findCategory(categoryId)
                .orElseThrow(() -> new BlacklistCategoryNotFoundException(categoryId));
        final BlacklistCategoryData category = validator.validateCategory(command.json(), current);
        repository.updateCategory(category, user.getId(), now());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(categoryId).build();
    }

    static BlacklistStatus statusFor(BlacklistEntryValues values, LocalDate today) {
        return values.reviewDate() != null && !values.reviewDate().isAfter(today) ? BlacklistStatus.PENDING_REVIEW : BlacklistStatus.ACTIVE;
    }

    private BlacklistEntryData load(Long clientId, Long entryId, LocalDate today) {
        return repository.findById(entryId, today).filter(e -> e.getClientId().equals(clientId))
                .orElseThrow(() -> new BlacklistEntryNotFoundException(clientId, entryId));
    }

    private static OffsetDateTime now() {
        return DateUtils.getAuditOffsetDateTime();
    }

    private static CommandProcessingResultBuilder result(JsonCommand command, Long clientId, Long entryId) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(entryId);
    }
}
