/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.savings.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.savings.transaction.SavingsAccountForceWithdrawalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.savings.transaction.SavingsDepositBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.savings.transaction.SavingsWithdrawalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchTransactionAccessService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.SavingsTransactionBooleanValues;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransaction;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsChannelLimitDirection;
import org.apache.fineract.portfolio.savings.exception.DepositAccountTransactionNotAllowedException;
import org.apache.fineract.portfolio.savings.service.DepositAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTransfersService;
import org.apache.fineract.portfolio.savings.service.SavingsChannelLimitCommand;
import org.apache.fineract.portfolio.savings.service.SavingsChannelLimitHold;
import org.apache.fineract.portfolio.savings.service.SavingsChannelLimitService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The deposit and withdrawal paths of the Micropay savings domain service: the cashier check, account blocks, channel
 * limits, the withdrawal rules, balance checks, the transaction office, journal entries and business events. The
 * account itself is mocked: its arithmetic belongs to upstream {@code SavingsAccount}.
 */
@ExtendWith(MockitoExtension.class)
class MicropaySavingsAccountDomainServiceJpaTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 15);
    private static final BigDecimal AMOUNT = new BigDecimal("250");
    private static final long TXN_ID = 500L;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private SavingsAccountRepositoryWrapper savingsAccountRepository;
    @Mock
    private SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    @Mock
    private JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private DepositAccountOnHoldTransactionRepository onHoldRepository;
    @Mock
    private BusinessEventNotifierService events;
    @Mock
    private CrossBranchTransactionAccessService crossBranch;
    @Mock
    private CashierTransactionDataValidator cashierValidator;
    @Mock
    private SavingsChannelLimitService channelLimits;
    @Mock
    private SavingsAccountPostInterestService postInterestService;
    @Mock
    private SavingsAccountTransfersService transfersService;
    @Mock
    private SavingsAccountInterestCalculationService interestCalculationService;
    @Mock
    private DepositAccountInterestCalculationService depositInterestCalculationService;

    private MicropaySavingsAccountDomainServiceJpa service;
    private AppUser user;
    private Office homeOffice;
    private PaymentDetail cash;
    private SavingsChannelLimitHold hold;
    private SavingsAccountTransaction transaction;
    private final Map<String, Object> bridgeData = Map.of("savingsId", 42L);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        this.service = new MicropaySavingsAccountDomainServiceJpa(this.savingsAccountRepository, this.savingsAccountTransactionRepository,
                this.journalEntryWritePlatformService, this.configurationDomainService, this.context, this.onHoldRepository, this.events,
                this.crossBranch, this.cashierValidator, this.channelLimits, this.postInterestService, this.transfersService,
                this.interestCalculationService, this.depositInterestCalculationService);

        this.user = mock(AppUser.class);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        this.homeOffice = mock(Office.class);
        this.cash = mock(PaymentDetail.class);
        this.hold = new SavingsChannelLimitHold(AMOUNT, List.of());
        lenient().when(this.channelLimits.authorize(any())).thenReturn(this.hold);
        this.transaction = mock(SavingsAccountTransaction.class);
        lenient().when(this.transaction.getId()).thenReturn(TXN_ID);
        lenient().when(this.crossBranch.resolveTransactionOffice(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("default");
        ThreadLocalContextUtil.reset();
    }

    /**
     * An account that allows the transaction and holds nothing on hold; withdraw and deposit return the transaction.
     */
    private <T extends SavingsAccount> T account(final Class<T> type) {
        final T account = mock(type);
        lenient().when(account.getCurrency()).thenReturn(new MonetaryCurrency("UGX", 0, null));
        lenient().when(account.office()).thenReturn(this.homeOffice);
        lenient().when(account.allowWithdrawal()).thenReturn(true);
        lenient().when(account.allowDeposit()).thenReturn(true);
        lenient().when(account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        lenient().when(account.getTransactionReplacements()).thenReturn(List.of());
        lenient().when(account.deriveAccountingBridgeData(anyString(), any(), any(), anyBoolean(), anyBoolean(), any()))
                .thenReturn(this.bridgeData);
        lenient().when(account.withdraw(any(), anyBoolean(), anyBoolean(), any(), anyString(), any(), anyBoolean()))
                .thenReturn(this.transaction);
        lenient().when(account.deposit(any(), any(), anyBoolean(), any(), anyString())).thenReturn(this.transaction);
        return account;
    }

    private SavingsAccount account() {
        return account(SavingsAccount.class);
    }

    /** accountTransfer, regular, applyWithdrawFee, interestTransfer, exceptionForBalanceCheck, forceWithdrawal. */
    private static SavingsTransactionBooleanValues flags(final boolean accountTransfer, final boolean regular, final boolean force) {
        return new SavingsTransactionBooleanValues(accountTransfer, regular, false, false, false, force);
    }

    private SavingsAccountTransaction withdraw(final SavingsAccount account, final SavingsTransactionBooleanValues flags) {
        return this.service.handleWithdrawal(account, FMT, DATE, AMOUNT, this.cash, flags, false);
    }

    private SavingsAccountTransaction deposit(final SavingsAccount account, final boolean accountTransfer, final boolean regular) {
        return this.service.handleDeposit(account, FMT, DATE, AMOUNT, this.cash, accountTransfer, regular, false);
    }

    private SavingsChannelLimitCommand authorizedCommand() {
        final ArgumentCaptor<SavingsChannelLimitCommand> command = ArgumentCaptor.forClass(SavingsChannelLimitCommand.class);
        verify(this.channelLimits).authorize(command.capture());
        return command.getValue();
    }

    private void assertNothingSaved(final SavingsAccount account) {
        verify(this.savingsAccountTransactionRepository, never()).saveAndFlush(any());
        verify(this.channelLimits, never()).record(any(), any());
        verify(this.savingsAccountRepository, never()).save(account);
        verify(this.savingsAccountRepository, never()).saveAndFlush(account);
        verifyNoInteractions(this.journalEntryWritePlatformService, this.events);
    }

    // ---- withdrawal

    @Test
    void cashWithdrawalChecksTheCashierAndPostsEverything() {
        final SavingsAccount account = account();

        assertSame(this.transaction, withdraw(account, flags(false, true, false)));

        verify(this.cashierValidator).validateCashOut(this.user, this.cash, "UGX", AMOUNT);
        final SavingsChannelLimitCommand command = authorizedCommand();
        assertEquals(SavingsChannelLimitDirection.DEBIT, command.direction());
        assertSame(account, command.account());
        assertEquals(AMOUNT, command.amount());
        assertTrue(command.regularTransaction());
        assertFalse(command.accountTransfer());

        final InOrder order = inOrder(this.savingsAccountTransactionRepository, this.channelLimits, this.savingsAccountRepository,
                this.journalEntryWritePlatformService, this.transfersService, this.events);
        order.verify(this.savingsAccountTransactionRepository).saveAndFlush(this.transaction);
        order.verify(this.channelLimits).record(this.hold, TXN_ID);
        order.verify(this.savingsAccountRepository).save(account);
        order.verify(this.journalEntryWritePlatformService).createJournalEntriesForSavings(this.bridgeData);
        order.verify(this.transfersService).updateSavingsTransactionReferences(List.of());
        order.verify(this.events).notifyPostBusinessEvent(isA(SavingsWithdrawalBusinessEvent.class));
    }

    @Test
    void accountTransferWithdrawalSkipsTheCashierCheck() {
        withdraw(account(), flags(true, true, false));

        verifyNoInteractions(this.cashierValidator);
    }

    @Test
    void systemWithdrawalSkipsTheCashierCheck() {
        withdraw(account(), flags(false, false, false));

        verifyNoInteractions(this.cashierValidator);
    }

    @Test
    void blockedAccountRefusesAWithdrawalBeforeTheChannelLimit() {
        final SavingsAccount account = account();
        doThrow(new GeneralPlatformDomainRuleException("error.msg.blocked", "blocked")).when(account).validateForAccountBlock();

        assertThrows(GeneralPlatformDomainRuleException.class, () -> withdraw(account, flags(false, true, false)));

        verify(this.channelLimits, never()).authorize(any());
        assertNothingSaved(account);
    }

    @Test
    void debitBlockRefusesAWithdrawal() {
        final SavingsAccount account = account();
        doThrow(new GeneralPlatformDomainRuleException("error.msg.debit.blocked", "debit blocked")).when(account).validateForDebitBlock();

        assertThrows(GeneralPlatformDomainRuleException.class, () -> withdraw(account, flags(false, true, false)));

        verify(account, never()).validateForCreditBlock();
        assertNothingSaved(account);
    }

    @Test
    void channelLimitRefusalStopsTheWithdrawal() {
        final SavingsAccount account = account();
        when(this.channelLimits.authorize(any())).thenThrow(new GeneralPlatformDomainRuleException("error.msg.limit", "over the limit"));

        assertThrows(GeneralPlatformDomainRuleException.class, () -> withdraw(account, flags(false, true, false)));

        verify(account, never()).withdraw(any(), anyBoolean(), anyBoolean(), any(), anyString(), any(), anyBoolean());
        assertNothingSaved(account);
    }

    @Test
    void accountThatDoesNotAllowWithdrawalsRefusesARegularOne() {
        final SavingsAccount account = account();
        when(account.allowWithdrawal()).thenReturn(false);
        when(account.depositAccountType()).thenReturn(DepositAccountType.FIXED_DEPOSIT);

        assertThrows(DepositAccountTransactionNotAllowedException.class, () -> withdraw(account, flags(false, true, false)));

        assertNothingSaved(account);
    }

    @Test
    void accountThatDoesNotAllowWithdrawalsStillTakesASystemOne() {
        final SavingsAccount account = account();
        lenient().when(account.allowWithdrawal()).thenReturn(false);

        assertSame(this.transaction, withdraw(account, flags(false, false, false)));
    }

    @Test
    void failedBalanceCheckSavesNothing() {
        final SavingsAccount account = account();
        doThrow(new GeneralPlatformDomainRuleException("error.msg.insufficient", "insufficient balance")).when(account)
                .validateAccountBalanceConstraints(any(), anyBoolean(), any(), anyBoolean(), anyBoolean(), anyBoolean(), any());

        assertThrows(GeneralPlatformDomainRuleException.class, () -> withdraw(account, flags(false, true, false)));

        assertNothingSaved(account);
    }

    @Test
    void fundsOnHoldAreGivenToTheBalanceCheck() {
        final SavingsAccount account = account();
        when(account.getOnHoldFunds()).thenReturn(new BigDecimal("100"));
        final List<DepositAccountOnHoldTransaction> holds = List.of(mock(DepositAccountOnHoldTransaction.class));
        when(this.onHoldRepository.findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(account)).thenReturn(holds);

        withdraw(account, flags(false, true, false));

        verify(account).validateAccountBalanceConstraints(eq(AMOUNT), eq(false), eq(holds), eq(false), eq(false), anyBoolean(), any());
    }

    @Test
    void noFundsOnHoldMeansNoHoldLookup() {
        final SavingsAccount account = account();

        withdraw(account, flags(false, true, false));

        verifyNoInteractions(this.onHoldRepository);
        verify(account).validateAccountBalanceConstraints(eq(AMOUNT), eq(false), isNull(), eq(false), eq(false), anyBoolean(), any());
    }

    @Test
    void forceWithdrawalRaisesItsOwnEvent() {
        withdraw(account(), flags(false, true, true));

        verify(this.events).notifyPostBusinessEvent(isA(SavingsAccountForceWithdrawalBusinessEvent.class));
        verify(this.events, never()).notifyPostBusinessEvent(isA(SavingsWithdrawalBusinessEvent.class));
    }

    @Test
    void savingsToGlWithdrawsWithThatTypeAndKeepsTheGlAccount() {
        final SavingsAccount account = account();
        final GLAccount gl = mock(GLAccount.class);

        this.service.handleSavingsToGl(account, FMT, DATE, AMOUNT, null, flags(false, true, false), gl, false);

        verify(account).withdraw(any(), anyBoolean(), eq(false), any(), anyString(), eq(SavingsAccountTransactionType.SAVINGS_TO_GL),
                eq(false));
        verify(this.transaction).setGlAccount(gl);
    }

    @Test
    void plainWithdrawalHasNoGlAccount() {
        final SavingsAccount account = account();

        withdraw(account, flags(false, true, false));

        verify(account).withdraw(any(), anyBoolean(), eq(false), any(), anyString(), eq(SavingsAccountTransactionType.WITHDRAWAL),
                eq(false));
        verify(this.transaction, never()).setGlAccount(any());
    }

    @Test
    void crossBranchWithdrawalIsStampedWithTheServicingOffice() {
        final Office servicing = mock(Office.class);
        when(this.crossBranch.resolveTransactionOffice(this.homeOffice)).thenReturn(Optional.of(servicing));

        withdraw(account(), flags(false, true, false));

        verify(this.transaction).setTransactionOffice(servicing);
    }

    @Test
    void homeBranchWithdrawalIsNotStamped() {
        withdraw(account(), flags(false, true, false));

        verify(this.transaction, never()).setTransactionOffice(any());
    }

    @Test
    void withdrawalBeforeTheLastPostingPeriodRepostsInterest() {
        final SavingsAccount account = account();
        when(account.isBeforeLastPostingPeriod(DATE, false)).thenReturn(true);

        withdraw(account, flags(false, true, false));

        verify(this.postInterestService).postInterest(eq(account), any(), eq(DATE), anyBoolean(), anyBoolean(), any(), isNull(), eq(false),
                anyBoolean());
        verifyNoInteractions(this.interestCalculationService);
    }

    @Test
    void currentWithdrawalOnlyRecalculatesInterest() {
        final SavingsAccount account = account();

        withdraw(account, flags(false, true, false));

        verify(this.interestCalculationService).calculateInterestUsing(eq(account), any(), eq(DATE), anyBoolean(), anyBoolean(), any(),
                isNull(), eq(false), anyBoolean());
        verifyNoInteractions(this.postInterestService);
    }

    @Test
    void backdatedWithdrawalSavesTheRecalculatedTransactions() {
        final SavingsAccount account = account();
        final List<SavingsAccountTransaction> recalculated = List.of(mock(SavingsAccountTransaction.class));
        when(account.getSavingsAccountTransactionsWithPivotConfig()).thenReturn(recalculated);

        this.service.handleWithdrawal(account, FMT, DATE, AMOUNT, this.cash, flags(false, true, false), true);

        verify(account).findCurrentTransactionIdsWithPivotDateConfig();
        verify(account, never()).findExistingTransactionIds();
        verify(this.savingsAccountTransactionRepository).saveAllAndFlush(recalculated);
    }

    // ---- deposit

    @Test
    void cashDepositChecksTheCashierAndPostsEverything() {
        final SavingsAccount account = account();

        assertSame(this.transaction, deposit(account, false, true));

        verify(this.cashierValidator).validateActiveCashierRequiredForCashTransaction(this.user, this.cash);
        verify(account).validateForCreditBlock();
        verify(account, never()).validateForDebitBlock();
        assertEquals(SavingsChannelLimitDirection.CREDIT, authorizedCommand().direction());
        verify(account).deposit(any(), eq(SavingsAccountTransactionType.DEPOSIT), eq(false), any(), anyString());

        final InOrder order = inOrder(this.savingsAccountTransactionRepository, this.channelLimits, this.savingsAccountRepository,
                this.journalEntryWritePlatformService, this.events);
        order.verify(this.savingsAccountTransactionRepository).saveAndFlush(this.transaction);
        order.verify(this.channelLimits).record(this.hold, TXN_ID);
        order.verify(this.savingsAccountRepository).saveAndFlush(account);
        order.verify(this.journalEntryWritePlatformService).createJournalEntriesForSavings(this.bridgeData);
        order.verify(this.events).notifyPostBusinessEvent(isA(SavingsDepositBusinessEvent.class));
    }

    @Test
    void accountTransferDepositSkipsTheCashierCheck() {
        deposit(account(), true, true);

        verifyNoInteractions(this.cashierValidator);
    }

    @Test
    void creditBlockRefusesADeposit() {
        final SavingsAccount account = account();
        doThrow(new GeneralPlatformDomainRuleException("error.msg.credit.blocked", "credit blocked")).when(account)
                .validateForCreditBlock();

        assertThrows(GeneralPlatformDomainRuleException.class, () -> deposit(account, false, true));

        verify(this.channelLimits, never()).authorize(any());
        assertNothingSaved(account);
    }

    @Test
    void accountThatDoesNotAllowDepositsRefusesARegularOne() {
        final SavingsAccount account = account();
        when(account.allowDeposit()).thenReturn(false);
        when(account.depositAccountType()).thenReturn(DepositAccountType.FIXED_DEPOSIT);

        assertThrows(DepositAccountTransactionNotAllowedException.class, () -> deposit(account, false, true));

        assertNothingSaved(account);
    }

    @Test
    void glToSavingsDepositsWithThatTypeAndKeepsTheGlAccount() {
        final SavingsAccount account = account();
        final GLAccount gl = mock(GLAccount.class);

        this.service.handleGlToSavings(account, FMT, DATE, AMOUNT, null, gl, false);

        verify(account).deposit(any(), eq(SavingsAccountTransactionType.GL_TO_SAVINGS), eq(false), any(), anyString());
        verify(this.transaction).setGlAccount(gl);
    }

    @Test
    void crossBranchDepositIsStampedWithTheServicingOffice() {
        final Office servicing = mock(Office.class);
        when(this.crossBranch.resolveTransactionOffice(this.homeOffice)).thenReturn(Optional.of(servicing));

        deposit(account(), false, true);

        verify(this.transaction).setTransactionOffice(servicing);
    }

    @Test
    void transferIntoARecurringDepositPaysItsInstalments() {
        final RecurringDepositAccount account = account(RecurringDepositAccount.class);
        when(this.transaction.getAmount()).thenReturn(AMOUNT);

        deposit(account, true, true);

        verify(account).updateDepositAmount(AMOUNT);
        verify(account).handleScheduleInstallments(this.transaction);
        verify(this.depositInterestCalculationService).updateMaturityDateAndAmount(eq(account), any(), eq(false), anyBoolean(), any());
        verify(account).updateOverduePayments(DATE);
    }

    @Test
    void directDepositIntoARecurringDepositLeavesTheScheduleToTheDepositService() {
        final RecurringDepositAccount account = account(RecurringDepositAccount.class);

        deposit(account, false, true);

        verify(account, never()).handleScheduleInstallments(any());
        verifyNoInteractions(this.depositInterestCalculationService);
    }

    @Test
    void dividendPayoutIsADepositOfThatType() {
        final SavingsAccount account = account();

        this.service.handleDividendPayout(account, DATE, AMOUNT, false);

        verify(account).deposit(any(), eq(SavingsAccountTransactionType.DIVIDEND_PAYOUT), eq(false), any(), anyString());
        verify(this.events).notifyPostBusinessEvent(isA(SavingsDepositBusinessEvent.class));
    }

    @Test
    void eachTransactionGetsItsOwnReference() {
        final SavingsAccount account = account();

        deposit(account, false, true);
        deposit(account, false, true);

        final ArgumentCaptor<String> refs = ArgumentCaptor.forClass(String.class);
        verify(account, org.mockito.Mockito.times(2)).deposit(any(), any(), anyBoolean(), any(), refs.capture());
        assertEquals(2, Set.copyOf(refs.getAllValues()).size());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({ "true, true, false, true", "true, false, false, false", "false, true, false, false",
            "true, true, true, true" })
    void aReversalReleasesTheLimitUndoesTheTransactionAndRecalculatesInterest(final boolean affectsInterest, final boolean closedPeriod,
            final boolean pivot, final boolean postedAgain) {
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        final SavingsAccount account = account();
        final SavingsAccountTransaction original = SavingsAccountTransaction.deposit(account, this.homeOffice, this.cash,
                DATE.minusDays(40), Money.of(account.getCurrency(), AMOUNT), "ref-1");
        original.setId(TXN_ID);
        final SavingsAccountTransaction reversed = org.mockito.Mockito.spy(original);
        lenient().doReturn(affectsInterest).when(reversed).isPostInterestCalculationRequired();
        lenient().when(account.isBeforeLastPostingPeriod(DATE.minusDays(40), pivot)).thenReturn(closedPeriod);

        final SavingsAccountTransaction reversal = this.service.handleReversal(account, List.of(reversed), pivot);

        assertTrue(reversal.isReversalTransaction());
        assertEquals(TXN_ID, org.springframework.test.util.ReflectionTestUtils.getField(reversal, "originalTxnId"));
        final InOrder order = inOrder(this.channelLimits, account, this.savingsAccountRepository, this.savingsAccountTransactionRepository,
                this.journalEntryWritePlatformService);
        order.verify(this.channelLimits).release(TXN_ID);
        order.verify(account).undoTransaction(reversed, pivot);
        order.verify(account).validateAccountBalanceConstraintsMinimal(AMOUNT, false);
        order.verify(this.savingsAccountRepository).save(account);
        order.verify(this.savingsAccountTransactionRepository).saveAllAndFlush(List.of(reversal));
        order.verify(this.journalEntryWritePlatformService).createJournalEntriesForSavings(this.bridgeData);
        if (postedAgain) {
            verify(this.postInterestService).postInterest(eq(account), any(), eq(DATE), eq(false), anyBoolean(), any(), isNull(), eq(pivot),
                    eq(true));
            verifyNoInteractions(this.interestCalculationService);
        } else {
            verify(this.interestCalculationService).calculateInterestUsing(eq(account), any(), eq(DATE), eq(false), anyBoolean(), any(),
                    isNull(), eq(pivot), eq(true));
            verifyNoInteractions(this.postInterestService);
        }
    }

    @Test
    void aReversalThatOverdrawsTheAccountSavesNothing() {
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        final SavingsAccount account = account();
        doThrow(new IllegalStateException("insufficient")).when(account).validateAccountBalanceConstraintsMinimal(any(), anyBoolean());
        final SavingsAccountTransaction original = SavingsAccountTransaction.deposit(account, this.homeOffice, this.cash, DATE,
                Money.of(account.getCurrency(), AMOUNT), "ref-1");

        assertThrows(IllegalStateException.class, () -> this.service.handleReversal(account, List.of(original), false));

        assertNothingSaved(account);
        verify(this.savingsAccountTransactionRepository, never()).saveAllAndFlush(any());
    }
}
