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
package com.micropay.fineract.savings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.portfolio.account.data.AccountTransferDTO;
import org.apache.fineract.portfolio.account.data.PortfolioAccountData;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.domain.DepositAccountDomainService;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccount;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPaymentChannelAllowListService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class MicropayDepositAccountActivationFundingServiceTest {

    private static final Long DEPOSIT_ACCOUNT_ID = 50L;
    private static final Long SAVINGS_ACCOUNT_ID = 7L;
    private static final Long CLIENT_ID = 3L;
    private static final LocalDate ACTIVATION_DATE = LocalDate.of(2026, 11, 2);
    private static final BigDecimal AMOUNT = new BigDecimal("500000");
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final SavingsAccountRepositoryWrapper savingsAccountRepository = mock(SavingsAccountRepositoryWrapper.class);
    private final AccountAssociationsReadPlatformService associations = mock(AccountAssociationsReadPlatformService.class);
    private final AccountTransfersWritePlatformService transfers = mock(AccountTransfersWritePlatformService.class);
    private final PaymentDetailWritePlatformService paymentDetails = mock(PaymentDetailWritePlatformService.class);
    private final CashierTransactionDataValidator cashierValidator = mock(CashierTransactionDataValidator.class);
    private final DepositAccountDomainService depositAccountDomainService = mock(DepositAccountDomainService.class);
    private final SavingsAccountPaymentChannelAllowListService channelAllowList = mock(SavingsAccountPaymentChannelAllowListService.class);

    private final MicropayDepositAccountActivationFundingService service = new MicropayDepositAccountActivationFundingService(context,
            savingsAccountRepository, associations, transfers, paymentDetails, cashierValidator, depositAccountDomainService,
            channelAllowList);

    private final JsonCommand command = mock(JsonCommand.class);
    private final Money amount = mock(Money.class);
    private FixedDepositAccount fixedDeposit;
    private SavingsAccount savings;

    @BeforeEach
    void setUp() {
        when(amount.getAmount()).thenReturn(AMOUNT);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        // a JsonCommand answers null for a parameter that is not in the request (a bare mock would answer 0)
        when(command.longValueOfParameterNamed(anyString())).thenReturn(null);
        fixedDeposit = termDeposit(FixedDepositAccount.class);
        savings = savingsAccount(SAVINGS_ACCOUNT_ID, DepositAccountType.SAVINGS_DEPOSIT, true, CLIENT_ID, "UGX");
    }

    @Test
    void noFundingSourceKeepsStandardBehaviour() {
        assertThat(service.fundActivation(fixedDeposit, amount, command, FMT)).isFalse();
        verifyNoInteractions(transfers, depositAccountDomainService, paymentDetails);
    }

    @Test
    void sourceAccountWithoutFundingSourceIsRejected() {
        when(command.parameterExists(MicropayDepositAccountActivationFundingService.FROM_SAVINGS_ACCOUNT_ID_PARAM)).thenReturn(true);

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "requires.funding.source");
    }

    @Test
    void paymentTypeWithoutFundingSourceIsRejected() {
        when(command.parameterExists("paymentTypeId")).thenReturn(true);

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "requires.funding.source");
    }

    @Test
    void unknownFundingSourceIsRejected() {
        fundingSource("CHEQUE");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "fundingSource.invalid");
    }

    @Test
    void transferFromNamedSavingsAccount() {
        fundingSource("TRANSFER");
        fromSavingsAccount(SAVINGS_ACCOUNT_ID);

        assertThat(service.fundActivation(fixedDeposit, amount, command, FMT)).isTrue();

        final AccountTransferDTO transfer = capturedTransfer();
        assertThat(transfer.getFromAccountId()).isEqualTo(SAVINGS_ACCOUNT_ID);
        assertThat(transfer.getToAccountId()).isEqualTo(DEPOSIT_ACCOUNT_ID);
        assertThat(transfer.getTransactionAmount()).isEqualByComparingTo(AMOUNT);
        assertThat(transfer.getTransactionDate()).isEqualTo(ACTIVATION_DATE);
        assertThat(transfer.getToSavingsAccount()).isSameAs(fixedDeposit);
        assertThat(transfer.isRegularTransaction()).isFalse();
        verifyNoInteractions(depositAccountDomainService);
    }

    @Test
    void transferDefaultsToLinkedSavingsAccount() {
        fundingSource("transfer");
        final PortfolioAccountData linked = mock(PortfolioAccountData.class);
        when(linked.getId()).thenReturn(SAVINGS_ACCOUNT_ID);
        when(associations.retriveSavingsLinkedAssociation(DEPOSIT_ACCOUNT_ID)).thenReturn(linked);

        assertThat(service.fundActivation(fixedDeposit, amount, command, FMT)).isTrue();

        assertThat(capturedTransfer().getFromAccountId()).isEqualTo(SAVINGS_ACCOUNT_ID);
    }

    @Test
    void transferWithoutSourceOrLinkIsRejected() {
        fundingSource("TRANSFER");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "fromSavingsAccountId.cannot.be.blank");
        verifyNoInteractions(transfers);
    }

    @Test
    void transferWithPaymentTypeIsRejected() {
        fundingSource("TRANSFER");
        fromSavingsAccount(SAVINGS_ACCOUNT_ID);
        when(command.parameterExists("paymentTypeId")).thenReturn(true);

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "not.supported.for.transfer");
    }

    @Test
    void transferFromInactiveSavingsIsRejected() {
        fundingSource("TRANSFER");
        fromSavingsAccount(8L);
        savingsAccount(8L, DepositAccountType.SAVINGS_DEPOSIT, false, CLIENT_ID, "UGX");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "not.active");
        verifyNoInteractions(transfers);
    }

    @Test
    void transferFromAnotherTermDepositIsRejected() {
        fundingSource("TRANSFER");
        fromSavingsAccount(8L);
        savingsAccount(8L, DepositAccountType.FIXED_DEPOSIT, true, CLIENT_ID, "UGX");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "not.a.savings.account");
    }

    @Test
    void transferFromAnotherCustomerIsRejected() {
        fundingSource("TRANSFER");
        fromSavingsAccount(8L);
        savingsAccount(8L, DepositAccountType.SAVINGS_DEPOSIT, true, 99L, "UGX");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "not.same.holder");
    }

    @Test
    void transferInAnotherCurrencyIsRejected() {
        fundingSource("TRANSFER");
        fromSavingsAccount(8L);
        savingsAccount(8L, DepositAccountType.SAVINGS_DEPOSIT, true, CLIENT_ID, "USD");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "currency.mismatch");
    }

    @Test
    void cashNeedsPaymentType() {
        fundingSource("CASH");

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "paymentTypeId.cannot.be.blank");
        verifyNoInteractions(depositAccountDomainService);
    }

    @Test
    void cashWithSourceAccountIsRejected() {
        fundingSource("CASH");
        when(command.parameterExists(MicropayDepositAccountActivationFundingService.FROM_SAVINGS_ACCOUNT_ID_PARAM)).thenReturn(true);

        assertValidationError(() -> service.fundActivation(fixedDeposit, amount, command, FMT), "not.supported.for.cash");
    }

    @Test
    void cashFixedDepositPostsWithPaymentDetailAfterCashierCheck() {
        fundingSource("CASH");
        final PaymentDetail paymentDetail = cashPayment();
        final AppUser user = mock(AppUser.class);
        when(context.authenticatedUser()).thenReturn(user);

        assertThat(service.fundActivation(fixedDeposit, amount, command, FMT)).isTrue();

        final InOrder order = inOrder(channelAllowList, cashierValidator, depositAccountDomainService);
        order.verify(channelAllowList).validatePaymentTypeAllowed(fixedDeposit, paymentDetail);
        order.verify(cashierValidator).validateActiveCashierRequiredForCashTransaction(user, paymentDetail);
        order.verify(depositAccountDomainService).handleFDDeposit(fixedDeposit, FMT, ACTIVATION_DATE, AMOUNT, paymentDetail);
        verifyNoInteractions(transfers);
    }

    @Test
    void cashRecurringDepositPostsAsActivationDeposit() {
        fundingSource("CASH");
        final RecurringDepositAccount recurringDeposit = termDeposit(RecurringDepositAccount.class);
        final PaymentDetail paymentDetail = cashPayment();

        assertThat(service.fundActivation(recurringDeposit, amount, command, FMT)).isTrue();

        verify(depositAccountDomainService).handleRDDeposit(recurringDeposit, FMT, ACTIVATION_DATE, AMOUNT, paymentDetail, false);
        verify(depositAccountDomainService, never()).handleFDDeposit(any(), any(), any(), any(), any());
    }

    @Test
    void transferIntoRecurringDepositPaysInstalmentsAndRefreshesMaturity() {
        final RecurringDepositAccount recurringDeposit = mock(RecurringDepositAccount.class);
        final SavingsAccountTransaction deposit = mock(SavingsAccountTransaction.class);
        when(deposit.getAmount()).thenReturn(AMOUNT);
        final MathContext mc = MathContext.DECIMAL64;

        MicropaySavingsAccountDomainServiceJpa.applyTransferToRecurringDepositSchedule(recurringDeposit, deposit, mc, false, 1,
                ACTIVATION_DATE);

        final InOrder order = inOrder(recurringDeposit);
        order.verify(recurringDeposit).updateDepositAmount(AMOUNT);
        order.verify(recurringDeposit).handleScheduleInstallments(deposit);
        order.verify(recurringDeposit).updateMaturityDateAndAmount(mc, false, false, 1);
        order.verify(recurringDeposit).updateOverduePayments(ACTIVATION_DATE);
    }

    private void fundingSource(final String value) {
        when(command.stringValueOfParameterNamed(MicropayDepositAccountActivationFundingService.FUNDING_SOURCE_PARAM)).thenReturn(value);
    }

    private void fromSavingsAccount(final Long id) {
        when(command.parameterExists(MicropayDepositAccountActivationFundingService.FROM_SAVINGS_ACCOUNT_ID_PARAM)).thenReturn(true);
        when(command.longValueOfParameterNamed(MicropayDepositAccountActivationFundingService.FROM_SAVINGS_ACCOUNT_ID_PARAM))
                .thenReturn(id);
    }

    private PaymentDetail cashPayment() {
        when(command.longValueOfParameterNamed("paymentTypeId")).thenReturn(1L);
        when(command.parameterExists("paymentTypeId")).thenReturn(true);
        final PaymentDetail paymentDetail = mock(PaymentDetail.class);
        when(paymentDetails.createAndPersistPaymentDetail(eq(command), any())).thenReturn(paymentDetail);
        return paymentDetail;
    }

    private AccountTransferDTO capturedTransfer() {
        final ArgumentCaptor<AccountTransferDTO> captor = ArgumentCaptor.forClass(AccountTransferDTO.class);
        verify(transfers).transferFunds(captor.capture());
        return captor.getValue();
    }

    private <T extends SavingsAccount> T termDeposit(final Class<T> type) {
        final T account = mock(type);
        when(account.getId()).thenReturn(DEPOSIT_ACCOUNT_ID);
        when(account.clientId()).thenReturn(CLIENT_ID);
        when(account.getActivationDate()).thenReturn(ACTIVATION_DATE);
        final MonetaryCurrency currency = mock(MonetaryCurrency.class);
        when(currency.getCode()).thenReturn("UGX");
        when(account.getCurrency()).thenReturn(currency);
        return account;
    }

    private SavingsAccount savingsAccount(final Long id, final DepositAccountType type, final boolean active, final Long clientId,
            final String currencyCode) {
        final SavingsAccount account = mock(SavingsAccount.class);
        when(account.getId()).thenReturn(id);
        when(account.depositAccountType()).thenReturn(type);
        when(account.isActive()).thenReturn(active);
        when(account.clientId()).thenReturn(clientId);
        final MonetaryCurrency currency = mock(MonetaryCurrency.class);
        when(currency.getCode()).thenReturn(currencyCode);
        when(account.getCurrency()).thenReturn(currency);
        when(savingsAccountRepository.findOneWithNotFoundDetection(id)).thenReturn(account);
        return account;
    }

    private static void assertValidationError(final Runnable call, final String codeSuffix) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(PlatformApiDataValidationException.class, e -> assertThat(e.getErrors())
                .anySatisfy(error -> assertThat(error.getUserMessageGlobalisationCode()).endsWith(codeSuffix)));
    }
}
