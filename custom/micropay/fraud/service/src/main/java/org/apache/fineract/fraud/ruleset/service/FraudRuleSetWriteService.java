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
package org.apache.fineract.fraud.ruleset.service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.data.StoredFraudRuleSet;
import org.apache.fineract.fraud.ruleset.exception.FraudRuleSetNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Versions of the fraud rules. A new version starts as a DRAFT copy of the one in force with the changes sent; it can
 * be changed until it is sent for approval (PENDING). A user other than the one who made it, last changed it or sent it
 * approves it, effective at once or from a later time, or rejects it back to a draft with a reason. A version approved
 * for a later time can be cancelled until then. The fraud engine reads the version in force within a minute; the large
 * cash report reads it at each run.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FraudRuleSetWriteService {

    private final PlatformSecurityContext context;
    private final FraudRuleSetRepository repository;
    private final FraudRuleSetDataValidator validator;

    @Transactional
    public CommandProcessingResult create(JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        if (repository.hasOpenVersion()) {
            throw new GeneralPlatformDomainRuleException("error.msg.fraud.rule.set.open.version.exists",
                    "A version of the fraud rules is already being prepared or waiting for approval; finish it first");
        }
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final FraudRuleSettings base = repository.findInForce(now).map(StoredFraudRuleSet::settings).orElse(FraudRuleSettings.DEFAULTS);
        final FraudRuleSetDataValidator.SettingsValues values = validator.validateSettings(command.json(), base, null);
        final int version = repository.nextVersion();
        final Long id = repository.insert(version, values.settings().toJson(), values.description(), userId, now);
        return result(command, id, Map.of("versionNo", version, "status", FraudRuleSetConstants.DRAFT));
    }

    @Transactional
    public CommandProcessingResult update(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFraudRuleSet current = load(id, FraudRuleSetConstants.DRAFT, "changed");
        final FraudRuleSetDataValidator.SettingsValues values = validator.validateSettings(command.json(), current.settings(),
                current.description());
        repository.update(id, values.settings().toJson(), values.description(), userId, DateUtils.getAuditLocalDateTime());
        final Map<String, Object> changes = new LinkedHashMap<>();
        values.settings().flatten().forEach((path, value) -> {
            if (!Objects.equals(value, current.settings().flatten().get(path))) {
                changes.put(path, value.toString());
            }
        });
        if (!Objects.equals(values.description(), current.description())) {
            changes.put(FraudRuleSetConstants.DESCRIPTION_PARAM, values.description());
        }
        return result(command, id, changes);
    }

    @Transactional
    public CommandProcessingResult delete(Long id, JsonCommand command) {
        context.authenticatedUser();
        load(id, FraudRuleSetConstants.DRAFT, "discarded");
        repository.delete(id);
        return result(command, id, Map.of());
    }

    @Transactional
    public CommandProcessingResult submit(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        load(id, FraudRuleSetConstants.DRAFT, "sent for approval");
        repository.submit(id, userId, DateUtils.getAuditLocalDateTime());
        return result(command, id, Map.of("status", FraudRuleSetConstants.PENDING));
    }

    @Transactional
    public CommandProcessingResult approve(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFraudRuleSet version = load(id, FraudRuleSetConstants.PENDING, "approved");
        if (Objects.equals(version.createdBy(), userId) || Objects.equals(version.lastModifiedBy(), userId)
                || Objects.equals(version.submittedBy(), userId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.fraud.rule.set.same.user",
                    "The fraud rules must be approved by a user other than the one who made, last changed or sent them", id);
        }
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final LocalDateTime effective = validator.validateApproval(command.json(), now);
        repository.approve(id, effective, userId, now);
        final String status = effective.isAfter(now) ? FraudRuleSetConstants.SCHEDULED : FraudRuleSetConstants.ACTIVE;
        log.info("Fraud rules version {} approved, effective from {}Z", version.versionNo(), effective);
        return result(command, id,
                Map.of("versionNo", version.versionNo(), "status", status, "effectiveFrom", FraudRuleSetRepository.isoUtc(effective)));
    }

    @Transactional
    public CommandProcessingResult reject(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        load(id, FraudRuleSetConstants.PENDING, "rejected");
        final String reason = validator.validateReason(command.json());
        repository.reject(id, reason, userId, DateUtils.getAuditLocalDateTime());
        return result(command, id, Map.of("status", FraudRuleSetConstants.DRAFT));
    }

    @Transactional
    public CommandProcessingResult cancel(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFraudRuleSet version = load(id, FraudRuleSetConstants.APPROVED, "cancelled");
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        if (version.effectiveFrom() == null || !version.effectiveFrom().isAfter(now)) {
            throw new GeneralPlatformDomainRuleException("error.msg.fraud.rule.set.already.effective",
                    "Version " + version.versionNo() + " of the fraud rules is already in effect and cannot be cancelled", id);
        }
        repository.cancel(id, userId, now);
        return result(command, id, Map.of("status", FraudRuleSetConstants.CANCELLED));
    }

    private StoredFraudRuleSet load(Long id, String expectedStatus, String verb) {
        final StoredFraudRuleSet version = repository.find(id).orElseThrow(() -> new FraudRuleSetNotFoundException(id));
        if (!expectedStatus.equals(version.status())) {
            final String state = switch (expectedStatus) {
                case FraudRuleSetConstants.DRAFT -> "a draft";
                case FraudRuleSetConstants.PENDING -> "waiting for approval";
                default -> "scheduled";
            };
            throw new GeneralPlatformDomainRuleException(
                    "error.msg.fraud.rule.set.not." + expectedStatus.toLowerCase(java.util.Locale.ROOT),
                    "Version " + version.versionNo() + " of the fraud rules is not " + state + " and cannot be " + verb, id);
        }
        return version;
    }

    private static CommandProcessingResult result(JsonCommand command, Long id, Map<String, Object> changes) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(id).with(changes).build();
    }
}
