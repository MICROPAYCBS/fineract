/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.monetary.handler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.organisation.monetary.service.LegalTenderWritePlatformService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LegalTenderCommandHandlerTest {

    @Mock
    private LegalTenderWritePlatformService writePlatformService;

    @Test
    void createUsesCurrencyFromTransactionId() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.getTransactionId()).thenReturn("USD");
        when(this.writePlatformService.createLegalTender("USD", command)).thenReturn(CommandProcessingResult.empty());

        new CreateLegalTenderCommandHandler(this.writePlatformService).processCommand(command);

        verify(this.writePlatformService).createLegalTender("USD", command);
    }

    @Test
    void updateUsesCurrencyAndEntityId() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.getTransactionId()).thenReturn("USD");
        when(command.entityId()).thenReturn(18L);
        when(this.writePlatformService.updateLegalTender("USD", 18L, command)).thenReturn(CommandProcessingResult.empty());

        new UpdateLegalTenderCommandHandler(this.writePlatformService).processCommand(command);

        verify(this.writePlatformService).updateLegalTender("USD", 18L, command);
    }

    @Test
    void deleteUsesCurrencyAndEntityId() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.getTransactionId()).thenReturn("USD");
        when(command.entityId()).thenReturn(18L);
        when(this.writePlatformService.deleteLegalTender("USD", 18L, command)).thenReturn(CommandProcessingResult.empty());

        new DeleteLegalTenderCommandHandler(this.writePlatformService).processCommand(command);

        verify(this.writePlatformService).deleteLegalTender("USD", 18L, command);
    }
}
