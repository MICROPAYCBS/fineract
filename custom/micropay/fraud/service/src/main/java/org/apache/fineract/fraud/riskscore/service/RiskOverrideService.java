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
package org.apache.fineract.fraud.riskscore.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.StoredRiskOverride;
import org.apache.fineract.fraud.riskscore.exception.RiskScoreNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tier overrides. One user asks for a tier with a reason; it takes effect when a different user approves it, replaces
 * any override in force and lasts until removed or past its expiry date.
 */
@Service
@RequiredArgsConstructor
public class RiskOverrideService {

    private final PlatformSecurityContext context;
    private final RiskScoreRepository repository;
    private final RiskScoreDataValidator validator;
    private final RiskScoreService scoreService;

    @Transactional
    public CommandProcessingResult request(Long clientId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final RiskScoreDataValidator.OverrideValues values = validator.validateOverride(command.json(), DateUtils.getBusinessLocalDate());
        return result(command, clientId, request(clientId, values.tier(), values.reason(), values.expiryDate(), userId));
    }

    /**
     * Records a request for approval. Used too when someone changes the risk profile on the customer's details.
     */
    @Transactional
    public Long request(Long clientId, RiskTier tier, String reason, LocalDate expiryDate, Long userId) {
        if (!repository.clientExists(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
        if (repository.findOverrideByStatus(clientId, RiskOverrideStatus.PENDING).isPresent()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.risk.override.already.pending",
                    "An override of this customer's risk tier is already waiting for approval", clientId);
        }
        return repository.insertOverride(clientId, tier, reason, expiryDate, userId, DateUtils.getAuditLocalDateTime());
    }

    @Transactional
    public CommandProcessingResult approve(Long clientId, Long overrideId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final String note = validator.validateNote(command.json(), RiskScoreConstants.OVERRIDE_RESOURCE, false);
        final StoredRiskOverride pending = load(clientId, overrideId, RiskOverrideStatus.PENDING);
        if (Objects.equals(pending.requestedBy(), userId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.risk.override.same.user",
                    "The override must be approved by a user other than the one who asked for it", overrideId);
        }
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        repository.findOverrideByStatus(clientId, RiskOverrideStatus.ACTIVE)
                .ifPresent(active -> repository.endOverride(active.id(), RiskOverrideStatus.SUPERSEDED, userId, now));
        repository.decideOverride(overrideId, RiskOverrideStatus.ACTIVE, userId, note, now);
        return withTier(command, clientId, overrideId, RiskScoreConstants.TRIGGER_OVERRIDE);
    }

    @Transactional
    public CommandProcessingResult reject(Long clientId, Long overrideId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final String note = validator.validateNote(command.json(), RiskScoreConstants.OVERRIDE_RESOURCE, true);
        load(clientId, overrideId, RiskOverrideStatus.PENDING);
        repository.decideOverride(overrideId, RiskOverrideStatus.REJECTED, userId, note, DateUtils.getAuditLocalDateTime());
        return result(command, clientId, overrideId);
    }

    /** Ends an override in force, or withdraws one still waiting for approval. */
    @Transactional
    public CommandProcessingResult remove(Long clientId, Long overrideId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        validator.validateNote(command.json(), RiskScoreConstants.OVERRIDE_RESOURCE, false);
        final StoredRiskOverride override = repository.findOverride(overrideId).filter(o -> o.clientId().equals(clientId))
                .orElseThrow(() -> new RiskScoreNotFoundException("client risk override", overrideId));
        if (override.status() != RiskOverrideStatus.ACTIVE && override.status() != RiskOverrideStatus.PENDING) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.risk.override.not.open",
                    "Override " + overrideId + " is no longer in force", overrideId);
        }
        repository.endOverride(overrideId, RiskOverrideStatus.REMOVED, userId, DateUtils.getAuditLocalDateTime());
        return withTier(command, clientId, overrideId, RiskScoreConstants.TRIGGER_OVERRIDE);
    }

    private CommandProcessingResult withTier(JsonCommand command, Long clientId, Long overrideId, String trigger) {
        final Map<String, Object> changes = new LinkedHashMap<>();
        scoreService.recalculate(clientId, trigger).ifPresent(outcome -> changes.put("effectiveTier", outcome.effectiveTier().name()));
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(overrideId)
                .with(changes).build();
    }

    private StoredRiskOverride load(Long clientId, Long overrideId, RiskOverrideStatus expected) {
        final StoredRiskOverride override = repository.findOverride(overrideId).filter(o -> o.clientId().equals(clientId))
                .orElseThrow(() -> new RiskScoreNotFoundException("client risk override", overrideId));
        if (override.status() != expected) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.risk.override.not.pending",
                    "Override " + overrideId + " is not waiting for approval", overrideId);
        }
        return override;
    }

    private static CommandProcessingResult result(JsonCommand command, Long clientId, Long overrideId) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(overrideId)
                .build();
    }
}
