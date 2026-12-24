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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UpdateJournalEntryCommandHandlerTest {

    @Mock
    private JournalEntryWritePlatformService writePlatformService;
    @InjectMocks
    private UpdateJournalEntryCommandHandler underTest;

    private final CommandProcessingResult result = CommandProcessingResult.empty();

    @Test
    void severalLinesGoToTheBatchUpdate() {
        final JsonCommand command = command("{\"entries\":[]}", 5L);
        when(this.writePlatformService.updateJournalEntryLineNarrations(command)).thenReturn(this.result);

        assertThat(this.underTest.processCommand(command)).isSameAs(this.result);
    }

    @Test
    void oneLineGoesToTheLineUpdate() {
        final JsonCommand command = command("{\"comments\":\"x\"}", 5L);
        when(this.writePlatformService.updateJournalEntryLineNarration(command)).thenReturn(this.result);

        assertThat(this.underTest.processCommand(command)).isSameAs(this.result);
    }

    @Test
    void aTransactionGoesToTheTransactionUpdate() {
        final JsonCommand command = command("{\"transactionComments\":\"x\"}", null);
        when(this.writePlatformService.updateJournalEntryNarration(command)).thenReturn(this.result);

        assertThat(this.underTest.processCommand(command)).isSameAs(this.result);
    }

    private JsonCommand command(final String json, final Long entryId) {
        return JsonCommand.from(json, JsonParser.parseString(json), new FromJsonHelper(), "JOURNALENTRY", entryId, null, null, null, null,
                null, null, "/journalentries", null, null, null, null, null);
    }
}
