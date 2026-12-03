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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.exception.RiskScoreNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets a country's risk level; NONE takes it off the list. Scores follow at their next calculation.
 */
@Service
@RequiredArgsConstructor
public class CountryRiskService {

    private final PlatformSecurityContext context;
    private final RiskScoreRepository repository;
    private final RiskScoreDataValidator validator;

    @Transactional
    public CommandProcessingResult update(Long countryId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        repository.findCountry(countryId).orElseThrow(() -> new RiskScoreNotFoundException("country", countryId));
        final RiskScoreDataValidator.CountryValues values = validator.validateCountry(command.json());
        if (values.level() == RiskLevel.NONE) {
            repository.deleteCountryRisk(countryId);
        } else {
            repository.saveCountryRisk(countryId, values.level().name(), values.source(), values.listDate(), values.confirmed(),
                    values.notes(), userId, DateUtils.getAuditLocalDateTime());
        }
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(countryId).build();
    }
}
