/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.cashvariance.handler;

import com.micropay.fineract.organisation.cashvariance.CashVarianceConstants;
import com.micropay.fineract.organisation.cashvariance.CashVarianceService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.stereotype.Service;

/**
 * Moves an overage out of the holding account, for example to income (CLEAR_CASHVARIANCE).
 */
@Service
@CommandType(entity = "CASHVARIANCE", action = "CLEAR")
@RequiredArgsConstructor
public class ClearCashVarianceCommandHandler implements NewCommandSourceHandler {

    private final CashVarianceService service;

    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        return service.resolve(command.entityId(), CashVarianceConstants.CLEAR, command);
    }
}
