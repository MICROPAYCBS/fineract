/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.cashpayout.handler;

import com.micropay.fineract.organisation.cashpayout.CashPayoutService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.stereotype.Service;

/** Receives cash into a cashier's till against an income, asset or liability account (CREATE_CASHPAYIN). */
@Service
@CommandType(entity = "CASHPAYIN", action = "CREATE")
@RequiredArgsConstructor
public class CreateCashPayinCommandHandler implements NewCommandSourceHandler {

    private final CashPayoutService service;

    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        return service.payIn(command.entityId(), command);
    }
}
