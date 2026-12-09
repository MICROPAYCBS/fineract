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
import com.micropay.fineract.privacy.consent.ClientConsentService;
import com.micropay.fineract.privacy.consent.ConsentStatus;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records that a client withdrew consent for a purpose (WITHDRAW_CLIENTCONSENT); effective at once. */
@Service
@CommandType(entity = PrivacyConstants.CONSENT_ENTITY, action = "WITHDRAW")
@RequiredArgsConstructor
@ConditionalOnProperty(value = PrivacyConstants.MODULE_ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
public class WithdrawClientConsentCommandHandler implements NewCommandSourceHandler {

    private final ClientConsentService service;

    @Transactional
    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        return service.record(command.entityId(), command, ConsentStatus.WITHDRAWN);
    }
}
