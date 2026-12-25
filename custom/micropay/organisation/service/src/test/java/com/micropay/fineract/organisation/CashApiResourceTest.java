/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.cashpayout.CashPayinApiResource;
import com.micropay.fineract.organisation.cashpayout.CashPayoutApiResource;
import com.micropay.fineract.organisation.cashpayout.CashPayoutService;
import com.micropay.fineract.organisation.cashpayout.handler.CreateCashPayinCommandHandler;
import com.micropay.fineract.organisation.cashpayout.handler.CreateCashPayoutCommandHandler;
import com.micropay.fineract.organisation.cashvariance.CashVarianceApiResource;
import com.micropay.fineract.organisation.cashvariance.CashVarianceService;
import com.micropay.fineract.organisation.cashvariance.handler.ClearCashVarianceCommandHandler;
import com.micropay.fineract.organisation.cashvariance.handler.DeclareCashVarianceCommandHandler;
import com.micropay.fineract.organisation.cashvariance.handler.RecoverCashVarianceCommandHandler;
import com.micropay.fineract.organisation.cashvariance.handler.WriteOffCashVarianceCommandHandler;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class CashApiResourceTest {

    private final CashPayoutService payouts = mock(CashPayoutService.class);
    private final CashVarianceService variances = mock(CashVarianceService.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    @SuppressWarnings("unchecked")
    private final DefaultToApiJsonSerializer<Object> json = mock(DefaultToApiJsonSerializer.class);
    private final CashPayoutApiResource payout = new CashPayoutApiResource(this.payouts, this.json, this.commands);
    private final CashPayinApiResource payin = new CashPayinApiResource(this.payouts, this.json, this.commands);
    private final CashVarianceApiResource variance = new CashVarianceApiResource(this.variances, this.json, this.commands);

    @TestFactory
    Stream<DynamicTest> everyChangeGoesThroughTheCommandPipeline() {
        return Stream.of(sends("CREATE_CASHPAYOUT", "/cashpayouts/cashiers/5", () -> this.payout.create(5L, "{\"a\":1}")),
                sends("CREATE_CASHPAYIN", "/cashpayins/cashiers/5", () -> this.payin.create(5L, " ")),
                sends("DECLARE_CASHVARIANCE", "/cashvariances/cashiers/5?command=close", () -> this.variance.close(5L, "CLOSE", null)),
                sends("RECOVER_CASHVARIANCE", "/cashvariances/5?command=recover", () -> this.variance.decide(5L, "recover", "{}")),
                sends("WRITEOFF_CASHVARIANCE", "/cashvariances/5?command=writeoff", () -> this.variance.decide(5L, "writeOff", "{}")),
                sends("CLEAR_CASHVARIANCE", "/cashvariances/5?command=clear", () -> this.variance.decide(5L, " clear ", "{}")));
    }

    private DynamicTest sends(final String permission, final String href, final Supplier<String> call) {
        return DynamicTest.dynamicTest(permission, () -> {
            final CommandProcessingResult result = CommandProcessingResult.resourceResult(1L);
            final CommandWrapper[] sent = new CommandWrapper[1];
            when(this.commands.logCommandSource(any())).thenAnswer(invocation -> {
                sent[0] = invocation.getArgument(0);
                return result;
            });
            when(this.json.serialize(result)).thenReturn(permission);
            assertThat(call.get()).isEqualTo(permission);
            assertThat(sent[0].getTaskPermissionName()).isEqualTo(permission);
            assertThat(sent[0].getEntityId()).isEqualTo(5L);
            assertThat(sent[0].getHref()).isEqualTo(href);
            assertThat(sent[0].getJson()).startsWith("{");
        });
    }

    @Test
    void unknownCommandsAreRefused() {
        assertThatThrownBy(() -> this.variance.close(5L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> this.variance.decide(5L, "forget", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
    }

    @Test
    void pagesAreFiftyRowsAndAtMostTwoHundred() {
        this.payout.list(1L, 2L, null, null);
        verify(this.payouts).list(1L, 2L, 0, 50);
        this.payout.list(1L, 2L, -3, 1000);
        verify(this.payouts).list(1L, 2L, 0, 200);
        this.payin.list(1L, 2L, null, null);
        verify(this.payouts).list("IN", 1L, 2L, 0, 50);
        this.payin.list(1L, 2L, 7, 0);
        verify(this.payouts).list("IN", 1L, 2L, 7, 1);
        this.variance.list("APPROVED", "SHORTAGE", 1L, 2L, null, null);
        verify(this.variances).list("APPROVED", "SHORTAGE", 1L, 2L, 0, 50);
        this.variance.list(null, null, null, null, 5, 500);
        verify(this.variances).list(null, null, null, null, 5, 200);
    }

    @Test
    void readsArePassedOn() {
        this.payout.one(5L);
        verify(this.payouts).one(5L);
        this.payin.one(5L);
        verify(this.payouts).one("IN", 5L);
        this.payout.accounts();
        verify(this.payouts).expenseAccounts();
        this.payin.accounts();
        verify(this.payouts).payInAccounts();
        this.variance.one(5L);
        verify(this.variances).one(5L);
    }

    @Test
    void everyHandlerCallsItsService() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.entityId()).thenReturn(5L);
        new CreateCashPayoutCommandHandler(this.payouts).processCommand(command);
        verify(this.payouts).payOut(5L, command);
        new CreateCashPayinCommandHandler(this.payouts).processCommand(command);
        verify(this.payouts).payIn(5L, command);
        new DeclareCashVarianceCommandHandler(this.variances).processCommand(command);
        verify(this.variances).close(5L, command);
        new RecoverCashVarianceCommandHandler(this.variances).processCommand(command);
        verify(this.variances).resolve(5L, "RECOVER", command);
        new WriteOffCashVarianceCommandHandler(this.variances).processCommand(command);
        verify(this.variances).resolve(5L, "WRITEOFF", command);
        new ClearCashVarianceCommandHandler(this.variances).processCommand(command);
        verify(this.variances).resolve(5L, "CLEAR", command);
    }
}
