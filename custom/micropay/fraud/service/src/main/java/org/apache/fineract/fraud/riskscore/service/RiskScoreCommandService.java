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
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The staff commands on one customer's score: recalculate now, and record a review.
 */
@Service
@RequiredArgsConstructor
public class RiskScoreCommandService {

    private final PlatformSecurityContext context;
    private final RiskScoreRepository repository;
    private final RiskScoreDataValidator validator;
    private final RiskScoreService scoreService;

    @Transactional
    public CommandProcessingResult recalculate(Long clientId, JsonCommand command) {
        context.authenticatedUser();
        if (!repository.clientExists(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
        final RiskScoreService.Outcome outcome = scoreService.recalculate(clientId, RiskScoreConstants.TRIGGER_MANUAL)
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.client.risk.score.client.closed",
                        "Closed, rejected and withdrawn customers are not scored", clientId));
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("score", outcome.score());
        changes.put("computedTier", outcome.computedTier().name());
        changes.put("effectiveTier", outcome.effectiveTier().name());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(clientId)
                .with(changes).build();
    }

    @Transactional
    public CommandProcessingResult review(Long clientId, JsonCommand command) {
        context.authenticatedUser();
        final String note = validator.validateReviewNote(command.json());
        final var next = scoreService.markReviewed(clientId, note);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(clientId)
                .with(Map.of("nextReviewDate", next.toString())).build();
    }
}
