/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.handler;

import static org.apache.fineract.fraud.hold.service.FraudHoldConstants.MODULE_ENABLED_PROPERTY;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.fraud.fia.service.FiaLctrService;
import org.apache.fineract.fraud.fia.service.FiaReportDataValidator;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A large cash transaction report run started by hand (RUN_FIALCTR). */
@Service
@CommandType(entity = "FIALCTR", action = "RUN")
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class RunFiaLctrCommandHandler implements NewCommandSourceHandler {

    private final FiaLctrService service;
    private final FiaReportDataValidator validator;

    @Transactional
    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        final FiaLctrService.RunResult run = service.run(validator.validateRunDate(command.json(), DateUtils.getBusinessLocalDate()));
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("outcome", run.outcome());
        changes.put("date", run.day().toString());
        changes.put("reference", run.reference());
        changes.put("status", run.status());
        changes.put("lines", run.lines());
        changes.put("needsReview", run.needsReview());
        changes.put("message", run.message());
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(run.reportId()).with(changes).build();
    }
}
