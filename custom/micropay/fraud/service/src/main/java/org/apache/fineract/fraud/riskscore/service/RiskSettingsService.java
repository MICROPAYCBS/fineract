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

import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.StoredRiskSettings;
import org.apache.fineract.fraud.riskscore.exception.RiskScoreNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Versions of the scoring settings. A new version starts as a DRAFT copy of the one in force with the changes sent; it
 * can be changed while a draft and goes live when a user other than its creator and last editor activates it. Scores
 * follow the new settings at their next calculation (the nightly job at the latest).
 */
@Service
@RequiredArgsConstructor
public class RiskSettingsService {

    private final PlatformSecurityContext context;
    private final RiskScoreRepository repository;
    private final RiskScoreDataValidator validator;

    @Transactional
    public CommandProcessingResult create(JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        if (repository.hasDraftSettings()) {
            throw new GeneralPlatformDomainRuleException("error.msg.risk.score.settings.draft.exists",
                    "A draft version of the scoring settings already exists; change or activate it instead");
        }
        final RiskScoreSettings base = repository.findActiveSettings().map(StoredRiskSettings::settings).orElse(RiskScoreSettings.DEFAULTS);
        final RiskScoreDataValidator.SettingsValues values = validator.validateSettings(command.json(), base, null);
        final int version = repository.nextSettingsVersion();
        final Long id = repository.insertSettings(version, values.settings().toJson(), values.description(), userId,
                DateUtils.getAuditLocalDateTime());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(id).with(Map.of("versionNo", version))
                .build();
    }

    @Transactional
    public CommandProcessingResult update(Long settingsId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredRiskSettings current = loadDraft(settingsId);
        final RiskScoreDataValidator.SettingsValues values = validator.validateSettings(command.json(), current.settings(),
                current.description());
        repository.updateSettings(settingsId, values.settings().toJson(), values.description(), userId, DateUtils.getAuditLocalDateTime());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(settingsId).build();
    }

    @Transactional
    public CommandProcessingResult activate(Long settingsId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredRiskSettings draft = loadDraft(settingsId);
        if (Objects.equals(draft.createdBy(), userId) || Objects.equals(draft.lastModifiedBy(), userId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.risk.score.settings.same.user",
                    "The settings must be activated by a user other than the one who created or last changed them", settingsId);
        }
        repository.activateSettings(settingsId, userId, DateUtils.getAuditLocalDateTime());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(settingsId)
                .with(Map.of("versionNo", draft.versionNo())).build();
    }

    @Transactional
    public CommandProcessingResult discard(Long settingsId, JsonCommand command) {
        context.authenticatedUser();
        loadDraft(settingsId);
        repository.deleteSettings(settingsId);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(settingsId).build();
    }

    private StoredRiskSettings loadDraft(Long settingsId) {
        final StoredRiskSettings settings = repository.findSettings(settingsId)
                .orElseThrow(() -> new RiskScoreNotFoundException("risk score settings", settingsId));
        if (!RiskScoreRepository.DRAFT.equals(settings.status())) {
            throw new GeneralPlatformDomainRuleException("error.msg.risk.score.settings.not.draft",
                    "Version " + settings.versionNo() + " of the scoring settings is not a draft and cannot be changed", settingsId);
        }
        return settings;
    }
}
