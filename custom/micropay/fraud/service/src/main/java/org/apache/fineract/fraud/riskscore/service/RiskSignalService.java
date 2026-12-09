/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.service;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The fraud engine reports a customer's alert counts whenever one of their alerts is raised or changes; the score is
 * recalculated at once and the tier in effect returned, so the engine can use it straight away.
 */
@Service
@RequiredArgsConstructor
public class RiskSignalService {

    private final PlatformSecurityContext context;
    private final RiskScoreRepository repository;
    private final RiskScoreDataValidator validator;
    private final RiskScoreService scoreService;

    @Transactional
    public CommandProcessingResult report(JsonCommand command) {
        context.authenticatedUser();
        final RiskScoreDataValidator.SignalValues values = validator.validateSignals(command.json());
        if (!repository.clientExists(values.clientId())) {
            throw new ClientNotFoundException(values.clientId());
        }
        repository.saveSignals(values.clientId(), values.signals(), DateUtils.getAuditLocalDateTime());
        final Map<String, Object> changes = new LinkedHashMap<>();
        scoreService.recalculate(values.clientId(), RiskScoreConstants.TRIGGER_FRAUD_ENGINE).ifPresent(outcome -> {
            changes.put("score", outcome.score());
            changes.put("effectiveTier", outcome.effectiveTier().name());
        });
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(values.clientId())
                .withEntityId(values.clientId()).with(changes).build();
    }
}
