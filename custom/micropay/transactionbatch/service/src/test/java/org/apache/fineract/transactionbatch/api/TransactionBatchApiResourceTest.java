/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.transactionbatch.handler.CopyTransactionBatchCommandHandler;
import org.apache.fineract.transactionbatch.handler.CreateTransactionBatchCommandHandler;
import org.apache.fineract.transactionbatch.handler.CreateTransactionBatchItemCommandHandler;
import org.apache.fineract.transactionbatch.handler.DeleteTransactionBatchCommandHandler;
import org.apache.fineract.transactionbatch.handler.DeleteTransactionBatchItemCommandHandler;
import org.apache.fineract.transactionbatch.handler.RepairTransactionBatchItemCommandHandler;
import org.apache.fineract.transactionbatch.handler.SubmitTransactionBatchCommandHandler;
import org.apache.fineract.transactionbatch.handler.UpdateTransactionBatchCommandHandler;
import org.apache.fineract.transactionbatch.handler.UpdateTransactionBatchItemCommandHandler;
import org.apache.fineract.transactionbatch.handler.UpdateTransactionBatchSettingsCommandHandler;
import org.apache.fineract.transactionbatch.service.TransactionBatchImportService;
import org.apache.fineract.transactionbatch.service.TransactionBatchReadPlatformService;
import org.apache.fineract.transactionbatch.service.TransactionBatchRepairService;
import org.apache.fineract.transactionbatch.service.TransactionBatchSettingService;
import org.apache.fineract.transactionbatch.service.TransactionBatchSubmitService;
import org.apache.fineract.transactionbatch.service.TransactionBatchWritePlatformService;
import org.glassfish.jersey.media.multipart.FormDataContentDisposition;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class TransactionBatchApiResourceTest {

    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final TransactionBatchReadPlatformService reads = mock(TransactionBatchReadPlatformService.class);
    private final TransactionBatchImportService imports = mock(TransactionBatchImportService.class);
    private final TransactionBatchApiResource resource = new TransactionBatchApiResource(this.commands, this.reads, this.imports);

    @TestFactory
    Stream<DynamicTest> everyChangeGoesThroughTheCommandPipeline() {
        return Stream.of(sends("CREATE_TRANSACTIONBATCH", null, null, () -> this.resource.create("{\"a\":1}")),
                sends("UPDATE_TRANSACTIONBATCH", 5L, null, () -> this.resource.update(5L, "{\"a\":1}")),
                sends("DELETE_TRANSACTIONBATCH", 5L, null, () -> this.resource.delete(5L)),
                sends("COPY_TRANSACTIONBATCH", 5L, null, () -> this.resource.command(5L, "copy", null)),
                sends("SUBMIT_TRANSACTIONBATCH", 5L, null, () -> this.resource.command(5L, "SUBMIT", " ")),
                sends("CREATE_TRANSACTIONBATCHITEM", 5L, null, () -> this.resource.addItem(5L, "{}")),
                sends("UPDATE_TRANSACTIONBATCHITEM", 6L, 5L, () -> this.resource.updateItem(5L, 6L, "{}")),
                sends("DELETE_TRANSACTIONBATCHITEM", 6L, 5L, () -> this.resource.deleteItem(5L, 6L)),
                sends("REPAIR_TRANSACTIONBATCHITEM", 6L, 9L, () -> this.resource.repair(5L, 6L, 9L, "repair", "{}")),
                sends("UPDATE_TRANSACTIONBATCHSETTING", null, null, () -> this.resource.updateSettings("{}")));
    }

    private DynamicTest sends(final String permission, final Long entity, final Long subentity,
            final Supplier<CommandProcessingResult> call) {
        return DynamicTest.dynamicTest(permission, () -> {
            final CommandProcessingResult result = CommandProcessingResult.resourceResult(1L);
            final CommandWrapper[] sent = new CommandWrapper[1];
            when(this.commands.logCommandSource(any())).thenAnswer(invocation -> {
                sent[0] = invocation.getArgument(0);
                return result;
            });
            assertThat(call.get()).isSameAs(result);
            assertThat(sent[0].getTaskPermissionName()).isEqualTo(permission);
            assertThat(sent[0].getEntityId()).isEqualTo(entity);
            assertThat(sent[0].getSubentityId()).isEqualTo(subentity);
            assertThat(sent[0].getJson()).startsWith("{");
        });
    }

    @Test
    void unknownCommandsAreRefused() {
        assertThatThrownBy(() -> this.resource.command(5L, "post", null)).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> this.resource.repair(5L, 6L, 9L, null, null)).isInstanceOf(UnrecognizedQueryParamException.class);
    }

    @Test
    void searchDatesAreIsoDates() {
        this.resource.search(1L, 2L, 3L, "c", "2026-12-01", " ", "POSTED", 0, 10, "code", "asc");
        verify(this.reads).search(1L, 2L, 3L, "c", LocalDate.of(2026, 12, 1), null, "POSTED", 0, 10, "code", "asc");
        assertThatThrownBy(() -> this.resource.search(null, null, null, null, null, "01/12/2026", null, null, null, null, null))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void readsAndImportsArePassedOn() {
        this.resource.template();
        verify(this.reads).template();
        this.resource.settings();
        verify(this.reads).settings();
        this.resource.accounts("a", "UGX", 5L);
        verify(this.reads).accounts("a", "UGX", 5L);
        this.resource.retrieve(5L, "items");
        verify(this.reads).retrieveOne(5L, "items");
        this.resource.summary(5L);
        verify(this.reads).summary(5L);
        this.resource.items(5L);
        verify(this.reads).items(5L);
        final InputStream file = new ByteArrayInputStream(new byte[0]);
        this.resource.importItems(5L, file, FormDataContentDisposition.name("file").fileName("a.csv").build());
        verify(this.imports).importFile(5L, "a.csv", file);
        this.resource.importItems(5L, null, null);
        verify(this.imports).importFile(5L, null, null);
    }

    @TestFactory
    Stream<DynamicTest> everyHandlerCallsItsService() {
        final TransactionBatchWritePlatformService writes = mock(TransactionBatchWritePlatformService.class);
        final TransactionBatchSubmitService submits = mock(TransactionBatchSubmitService.class);
        final TransactionBatchRepairService repairs = mock(TransactionBatchRepairService.class);
        final TransactionBatchSettingService settings = mock(TransactionBatchSettingService.class);
        final JsonCommand command = mock(JsonCommand.class);
        return Stream.of(handles(new CreateTransactionBatchCommandHandler(writes), command, () -> verify(writes).create(command)),
                handles(new UpdateTransactionBatchCommandHandler(writes), command, () -> verify(writes).update(command)),
                handles(new DeleteTransactionBatchCommandHandler(writes), command, () -> verify(writes).delete(command)),
                handles(new CopyTransactionBatchCommandHandler(writes), command, () -> verify(writes).copy(command)),
                handles(new CreateTransactionBatchItemCommandHandler(writes), command, () -> verify(writes).addItem(command)),
                handles(new UpdateTransactionBatchItemCommandHandler(writes), command, () -> verify(writes).updateItem(command)),
                handles(new DeleteTransactionBatchItemCommandHandler(writes), command, () -> verify(writes).deleteItem(command)),
                handles(new SubmitTransactionBatchCommandHandler(submits), command, () -> verify(submits).submit(command)),
                handles(new RepairTransactionBatchItemCommandHandler(repairs), command, () -> verify(repairs).repair(command)),
                handles(new UpdateTransactionBatchSettingsCommandHandler(settings), command, () -> verify(settings).update(command)));
    }

    private static DynamicTest handles(final NewCommandSourceHandler handler, final JsonCommand command, final Runnable expected) {
        return DynamicTest.dynamicTest(handler.getClass().getSimpleName(), () -> {
            handler.processCommand(command);
            expected.run();
        });
    }
}
