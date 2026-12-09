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
import com.micropay.fineract.privacy.erasure.ClientErasureService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Approves an erasure request and anonymises the customer (APPROVE_PRIVACYERASURE). The approver must not be the
 * requester.
 */
@Service
@CommandType(entity = "PRIVACYERASURE", action = "APPROVE")
@RequiredArgsConstructor
@ConditionalOnProperty(value = PrivacyConstants.MODULE_ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
public class ApprovePrivacyErasureCommandHandler implements NewCommandSourceHandler {

    private final ClientErasureService service;

    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        return service.approve(command.entityId(), command);
    }
}
