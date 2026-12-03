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
