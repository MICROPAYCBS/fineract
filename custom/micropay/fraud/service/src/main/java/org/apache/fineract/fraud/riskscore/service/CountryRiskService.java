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
