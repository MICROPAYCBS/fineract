/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.accounting.journalentry.handler;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@CommandType(entity = "JOURNALENTRY", action = "UPDATE")
@RequiredArgsConstructor
public class UpdateJournalEntryCommandHandler implements NewCommandSourceHandler {

    private final JournalEntryWritePlatformService writePlatformService;

    @Transactional
    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        if (command.parameterExists("entries")) {
            return this.writePlatformService.updateJournalEntryLineNarrations(command);
        }
        if (command.entityId() != null) {
            return this.writePlatformService.updateJournalEntryLineNarration(command);
        }
        return this.writePlatformService.updateJournalEntryNarration(command);
    }
}
