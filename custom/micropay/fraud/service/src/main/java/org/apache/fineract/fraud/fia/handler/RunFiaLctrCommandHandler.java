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
