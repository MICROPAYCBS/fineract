/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.handler;

import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.export.ClientPersonalDataExportService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records that a user exported a client's personal data (EXPORT_CLIENTPERSONALDATA), with the reason: an audit entry
 * and a privacy access log entry. The data itself is returned by the API after this command.
 */
@Service
@CommandType(entity = "CLIENTPERSONALDATA", action = "EXPORT")
@RequiredArgsConstructor
@ConditionalOnProperty(value = PrivacyConstants.MODULE_ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
public class ExportClientPersonalDataCommandHandler implements NewCommandSourceHandler {

    private final ClientPersonalDataExportService service;

    @Transactional
    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        return service.recordExport(command.entityId(), command);
    }
}
