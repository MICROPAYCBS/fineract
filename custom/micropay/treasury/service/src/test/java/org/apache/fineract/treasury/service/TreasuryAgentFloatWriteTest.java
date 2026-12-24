/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryAgentFloat;
import org.apache.fineract.treasury.domain.TreasuryAgentFloatRepository;
import org.apache.fineract.treasury.domain.TreasuryAgentFloatStatus;
import org.apache.fineract.treasury.domain.TreasuryFloatRequest;
import org.apache.fineract.treasury.domain.TreasuryFloatRequestRepository;
import org.apache.fineract.treasury.domain.TreasuryFloatRequestStatus;
import org.apache.fineract.treasury.domain.TreasuryFloatRequestType;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.serialization.TreasuryWorkflowDataValidator;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup.SavingsAccountInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Setting up agent floats, and the deposits and withdrawals their requests make. */
class TreasuryAgentFloatWriteTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 16);
    private static final long SAVINGS = 9L;
    private static final long PAYMENT_TYPE = 6L;

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryAgentFloatRepository floats = mock(TreasuryAgentFloatRepository.class);
    private final TreasuryFloatRequestRepository requests = mock(TreasuryFloatRequestRepository.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasurySettingService settings = mock(TreasurySettingService.class);
    private final SavingsAccountWritePlatformService savingsService = mock(SavingsAccountWritePlatformService.class);
    private final TreasuryAgentFloatWritePlatformServiceImpl service = new TreasuryAgentFloatWritePlatformServiceImpl(this.actor,
            new TreasuryWorkflowDataValidator(new FromJsonHelper()), this.floats, this.requests, this.accounts, this.lookup, this.settings,
            this.savingsService, new FromJsonHelper());

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        account(1L);
        account(2L);
        when(this.settings.requireFloatPaymentType("UGX")).thenReturn(PAYMENT_TYPE);
        when(this.lookup.savingsFundSourceGlAccount(3L, PAYMENT_TYPE)).thenReturn(Optional.of(70L));
        when(this.lookup.findClientSavingsAccount(SAVINGS))
                .thenReturn(Optional.of(new SavingsAccountInfo(SAVINGS, "000000009", 8L, 3L, 300, "UGX", 2L, new BigDecimal("1000"))));
        when(this.actor.userId(any())).thenReturn(3L);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aFloatIsCreatedActiveWithItsRange() {
        this.service.createAgentFloat(newFloat(8));

        final ArgumentCaptor<TreasuryAgentFloat> saved = ArgumentCaptor.forClass(TreasuryAgentFloat.class);
        verify(this.floats).saveAndFlush(saved.capture());
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(saved.getValue().getMinFloat()).isEqualByComparingTo("100");
        assertThat(saved.getValue().getMaxFloat()).isEqualByComparingTo("500");
        assertThat(saved.getValue().getTreasuryAccountId()).isEqualTo(1L);
    }

    @Test
    void aSavingsAccountOfAnotherClientOrAlreadyInUseIsRefused() {
        assertRefused("agent.float.savings.account.not.of.client", () -> this.service.createAgentFloat(newFloat(77)));
        when(this.floats.findBySavingsAccountIdAndStatus(SAVINGS, TreasuryAgentFloatStatus.ACTIVE))
                .thenReturn(List.of(new TreasuryAgentFloat()));
        assertRefused("agent.float.savings.account.in.use", () -> this.service.createAgentFloat(newFloat(8)));
        when(this.lookup.findClientSavingsAccount(SAVINGS)).thenReturn(Optional.empty());
        assertRefused("agent.float.savings.account.not.found", () -> this.service.createAgentFloat(newFloat(8)));
    }

    @Test
    void anUpdateReportsOnlyWhatChanged() {
        final TreasuryAgentFloat agentFloat = storedFloat();

        final CommandProcessingResult result = this.service.updateAgentFloat(4L,
                JsonCommand.from("{\"treasuryAccountId\": 2, \"minFloat\": 100.00, \"maxFloat\": 900}"));

        assertThat(result.getChanges()).containsOnlyKeys("treasuryAccountId", "maxFloat");
        assertThat(agentFloat.getTreasuryAccountId()).isEqualTo(2L);
        assertThat(agentFloat.getMaxFloat()).isEqualByComparingTo("900");
        assertThatThrownBy(() -> this.service.updateAgentFloat(4L, JsonCommand.from("{\"minFloat\": 1000}")))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void aFloatWithOpenRequestsStaysOpen() {
        final TreasuryAgentFloat agentFloat = storedFloat();
        when(this.requests.countByAgentFloatIdAndStatusIn(eq(4L), anyList())).thenReturn(1L, 0L);

        assertRefused("agent.float.open.requests", () -> this.service.closeAgentFloat(4L, JsonCommand.from("{}")));
        assertThat(agentFloat.isActive()).isTrue();
        this.service.closeAgentFloat(4L, JsonCommand.from("{}"));
        assertThat(agentFloat.getStatus()).isEqualTo(TreasuryAgentFloatStatus.CLOSED);
        assertRefused("agent.float.closed",
                () -> this.service.createFloatRequest(4L, JsonCommand.from("{\"requestType\": \"TOPUP\", \"amount\": 10}")));
    }

    @Test
    void aRequestIsCreatedApprovedAndCancelled() {
        storedFloat();
        this.service.createFloatRequest(4L, JsonCommand.from("{\"requestType\": \"topup\", \"amount\": 250, \"note\": \"Market day\"}"));
        final ArgumentCaptor<TreasuryFloatRequest> saved = ArgumentCaptor.forClass(TreasuryFloatRequest.class);
        verify(this.requests).saveAndFlush(saved.capture());
        final TreasuryFloatRequest request = saved.getValue();
        assertThat(request.getStatus()).isEqualTo(TreasuryFloatRequestStatus.REQUESTED);
        assertThat(request.getRequestedBy()).isEqualTo(3L);
        when(this.requests.findById(5L)).thenReturn(Optional.of(request));

        when(this.actor.userId(any())).thenReturn(4L);
        this.service.approveFloatRequest(5L, JsonCommand.from("{}"));
        assertThat(request.getStatus()).isEqualTo(TreasuryFloatRequestStatus.APPROVED);
        assertThat(request.getApprovedBy()).isEqualTo(4L);
        assertThat(request.getApprovedOnDate()).isEqualTo(TODAY);

        this.service.cancelFloatRequest(5L, JsonCommand.from("{\"note\": \"Not needed\"}"));
        assertThat(request.getStatus()).isEqualTo(TreasuryFloatRequestStatus.CANCELLED);
        assertThat(request.getNote()).isEqualTo("Not needed");
        assertRefused("float.request.cannot.cancel", () -> this.service.cancelFloatRequest(5L, JsonCommand.from("{}")));
    }

    @Test
    void aTopUpIsDepositedWithTheFloatPaymentType() {
        final TreasuryFloatRequest request = approved(TreasuryFloatRequestType.TOPUP);
        when(this.savingsService.deposit(eq(SAVINGS), any())).thenReturn(CommandProcessingResult.resourceResult(77L));

        this.service.executeFloatRequest(5L, JsonCommand.from("{}"));

        final ArgumentCaptor<JsonCommand> deposit = ArgumentCaptor.forClass(JsonCommand.class);
        verify(this.savingsService).deposit(eq(SAVINGS), deposit.capture());
        assertThat(deposit.getValue().bigDecimalValueOfParameterNamed("transactionAmount")).isEqualByComparingTo("250");
        assertThat(deposit.getValue().longValueOfParameterNamed("paymentTypeId")).isEqualTo(PAYMENT_TYPE);
        assertThat(deposit.getValue().localDateValueOfParameterNamed("transactionDate")).isEqualTo(TODAY);
        assertThat(deposit.getValue().stringValueOfParameterNamed("receiptNumber")).isEqualTo("TR-FLT-5");
        assertThat(request.getStatus()).isEqualTo(TreasuryFloatRequestStatus.EXECUTED);
        assertThat(request.getSavingsTransactionId()).isEqualTo(77L);
        assertThat(request.getExecutedOnDate()).isEqualTo(TODAY);
        assertRefused("float.request.invalid.status", () -> this.service.executeFloatRequest(5L, JsonCommand.from("{}")));
    }

    @Test
    void aSweepIsWithdrawnOnTheGivenDate() {
        approved(TreasuryFloatRequestType.SWEEP);
        when(this.savingsService.withdrawal(eq(SAVINGS), any())).thenReturn(CommandProcessingResult.resourceResult(78L));

        this.service.executeFloatRequest(5L, JsonCommand.from("{\"transactionDate\": \"2026-10-14\"}"));

        final ArgumentCaptor<JsonCommand> withdrawal = ArgumentCaptor.forClass(JsonCommand.class);
        verify(this.savingsService).withdrawal(eq(SAVINGS), withdrawal.capture());
        assertThat(withdrawal.getValue().localDateValueOfParameterNamed("transactionDate")).isEqualTo(LocalDate.of(2026, 10, 14));
    }

    @Test
    void aFutureExecutionMovesNoMoney() {
        approved(TreasuryFloatRequestType.TOPUP);

        assertRefused("float.request.future.date",
                () -> this.service.executeFloatRequest(5L, JsonCommand.from("{\"transactionDate\": \"2026-10-17\"}")));
        verifyNoInteractions(this.savingsService);
    }

    private static JsonCommand newFloat(final int clientId) {
        return JsonCommand.from("{\"clientId\": " + clientId
                + ", \"savingsAccountId\": 9, \"treasuryAccountId\": 1, \"minFloat\": 100, \"maxFloat\": 500}");
    }

    private void account(final Long id) {
        final TreasuryAccount account = new TreasuryAccount();
        account.setId(id);
        account.setCode("POOL-" + id);
        account.setGlAccountId(70L);
        account.setOfficeId(2L);
        account.setCurrencyCode("UGX");
        account.setStatus(TreasuryAccountStatus.ACTIVE);
        when(this.accounts.findById(id)).thenReturn(Optional.of(account));
    }

    private TreasuryAgentFloat storedFloat() {
        final TreasuryAgentFloat agentFloat = new TreasuryAgentFloat();
        agentFloat.setId(4L);
        agentFloat.setClientId(8L);
        agentFloat.setSavingsAccountId(SAVINGS);
        agentFloat.setTreasuryAccountId(1L);
        agentFloat.setMinFloat(new BigDecimal("100"));
        agentFloat.setMaxFloat(new BigDecimal("500"));
        agentFloat.setStatus(TreasuryAgentFloatStatus.ACTIVE);
        when(this.floats.findById(4L)).thenReturn(Optional.of(agentFloat));
        return agentFloat;
    }

    private TreasuryFloatRequest approved(final TreasuryFloatRequestType type) {
        storedFloat();
        final TreasuryFloatRequest request = new TreasuryFloatRequest();
        request.setId(5L);
        request.setAgentFloatId(4L);
        request.setRequestType(type);
        request.setAmount(new BigDecimal("250"));
        request.setStatus(TreasuryFloatRequestStatus.APPROVED);
        request.setRequestedBy(1L);
        request.setApprovedBy(2L);
        when(this.requests.findById(5L)).thenReturn(Optional.of(request));
        return request;
    }

    private static void assertRefused(final String code, final org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury." + code));
    }
}
