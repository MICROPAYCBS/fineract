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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformServiceUnavailableException;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.savings.SavingsPostInterestBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.account.PortfolioAccountType;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.client.domain.ClientTransactionRepository;
import org.apache.fineract.portfolio.savings.data.SavingsAccountData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionEnumData;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.GSIMRepositoy;
import org.apache.fineract.portfolio.savings.domain.GroupSavingsIndividualMonitoring;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.exception.PostInterestAsOnDateException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountTransactionNotFoundException;
import org.apache.fineract.portfolio.savings.exception.TransactionUpdateNotAllowedException;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestService;
import org.apache.fineract.portfolio.savings.service.SavingsChannelLimitService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Posting interest by hand and by the job, and undoing or adjusting a transaction: when each is refused, when interest
 * is posted again, and what happens to the total of a savings group.
 */
class MicropaySavingsInterestAndUndoTest {

    private static final long ID = 42L;
    private static final long TXN_ID = 500L;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final String FORMAT = "'locale': 'en', 'dateFormat': 'yyyy-MM-dd'";
    private static final String REPLACEMENT = "'transactionDate': '2026-12-12', 'transactionAmount': 80";
    private static final ExternalId EXTERNAL_ID = new ExternalId("ext-1");

    private final ServiceMocks mocks = new ServiceMocks();
    private MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl service;
    private SavingsAccountTransactionRepository transactions;
    private SavingsAccountPostInterestService posting;
    private SavingsAccount account;
    private SavingsAccountTransaction transaction;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("test", 6);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        this.service = this.mocks.build(MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl.class);
        this.transactions = this.mocks.get(SavingsAccountTransactionRepository.class);
        this.posting = this.mocks.get(SavingsAccountPostInterestService.class);

        this.account = mock(SavingsAccount.class);
        when(this.account.getId()).thenReturn(ID);
        when(this.account.getCurrency()).thenReturn(new MonetaryCurrency("UGX", 0, 0));
        when(this.account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(this.account.allowModify()).thenReturn(true);
        when(this.account.getNominalAnnualInterestRate()).thenReturn(BigDecimal.TEN);
        when(this.account.accountSubmittedOrActivationDate()).thenReturn(LocalDate.of(2026, 1, 1));
        final SavingsAccountAssembler assembler = this.mocks.get(SavingsAccountAssembler.class);
        for (final boolean pivot : new boolean[] { false, true }) {
            when(assembler.assembleFromInUserScope(ID, pivot)).thenReturn(this.account);
            when(assembler.assembleForTellerTransaction(ID, pivot)).thenReturn(this.account);
        }

        this.transaction = saved(TXN_ID);
        when(this.transactions.findOneByIdAndSavingsAccountId(TXN_ID, ID)).thenReturn(this.transaction);
        when(this.mocks.get(ExternalIdFactory.class).createFromCommand(any(), eq("externalId"))).thenReturn(EXTERNAL_ID);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("test");
        ThreadLocalContextUtil.reset();
    }

    private static SavingsAccountTransaction saved(final Long id) {
        final SavingsAccountTransaction made = mock(SavingsAccountTransaction.class);
        when(made.getId()).thenReturn(id);
        when(made.getTransactionDate()).thenReturn(TODAY.minusDays(3));
        when(made.getDateOf()).thenReturn(TODAY.minusDays(3));
        return made;
    }

    /** A posting made by the current request: it has no id yet. */
    private static SavingsAccountTransaction newPosting(final LocalDate date, final boolean manual) {
        final SavingsAccountTransaction made = saved(null);
        when(made.getTransactionDate()).thenReturn(date);
        when(made.getDateOf()).thenReturn(date);
        when(made.isInterestPosting()).thenReturn(true);
        when(made.isManualTransaction()).thenReturn(manual);
        return made;
    }

    private static JsonCommand command(final String fields) {
        return ServiceMocks.command("{" + fields + ", " + FORMAT + "}", ID, ID);
    }

    private void verifyPosted(final LocalDate on, final boolean pivot) {
        verify(this.posting).postInterest(eq(this.account), any(), eq(TODAY), eq(false), anyBoolean(), any(),
                on == null ? isNull() : eq(on), eq(pivot), eq(false));
    }

    private void verifyNotPosted() {
        verifyNoInteractions(this.posting);
    }

    // ---- posting interest

    @ParameterizedTest
    @CsvSource({ "null, error.msg.nullDatePassed", "'2025-12-31', error.msg.before activation date",
            "'2026-12-11', error.msg.countInterest", "'2026-12-16', error.msg.futureDate" })
    void interestCannotBePostedAsOnAnImpossibleDate(final String date, final String code) {
        when(this.account.getTransactions()).thenReturn(List.of(this.transaction));
        final String value = "null".equals(date) ? "null" : "'" + date + "'";

        assertThatThrownBy(() -> this.service.postInterest(command("'isPostInterestAsOn': true, 'transactionDate': " + value)))
                .isInstanceOfSatisfying(PostInterestAsOnDateException.class,
                        refused -> assertThat(refused.getGlobalisationMessageCode()).isEqualTo(code));

        verifyNotPosted();
        verify(this.mocks.get(SavingsAccountRepositoryWrapper.class), never()).saveAndFlush(any());
    }

    @Test
    void interestIsPostedAsOnTheChosenDateAndOnlyTheNewPostingIsSaved() {
        final SavingsAccountTransaction posted = newPosting(TODAY, true);
        when(this.account.getTransactions()).thenReturn(List.of(this.transaction, posted));

        this.service.postInterest(command("'postInterestManualOrAutomatic': true, 'transactionDate': '2026-12-15'"));

        verifyPosted(TODAY, false);
        verify(this.transactions).save(posted);
        verify(this.transactions, never()).save(this.transaction);
        verify(posted).updateExternalId(EXTERNAL_ID);
        verify(this.mocks.get(SavingsAccountDomainService.class)).postJournalEntries(eq(this.account), any(), any(), eq(false));
        verify(this.mocks.get(BusinessEventNotifierService.class)).notifyPostBusinessEvent(any(SavingsPostInterestBusinessEvent.class));
    }

    @Test
    void withThePivotDateTheExternalIdGoesToThePostingOfTheChosenDate() {
        final SavingsAccountTransaction other = newPosting(TODAY.minusDays(1), true);
        final SavingsAccountTransaction chosen = newPosting(TODAY, true);
        final SavingsAccountTransaction automatic = newPosting(TODAY, false);
        final List<SavingsAccountTransaction> loaded = List.of(this.transaction, automatic, other, chosen);
        when(this.mocks.get(SavingsAccountAssembler.class).getPivotConfigStatus()).thenReturn(true);
        when(this.account.getSavingsAccountTransactionsWithPivotConfig()).thenReturn(loaded);

        this.service.postInterest(command("'isPostInterestAsOn': true, 'transactionDate': '2026-12-15'"));

        verifyPosted(TODAY, true);
        verify(chosen).updateExternalId(EXTERNAL_ID);
        for (final SavingsAccountTransaction untouched : List.of(this.transaction, automatic, other)) {
            verify(untouched, never()).updateExternalId(any());
        }
        verify(this.transactions).saveAll(loaded);
        verify(this.transactions, never()).save(any());
    }

    @Test
    void aPostingWithoutAManualEntryLeavesTheExternalIdUnused() {
        final SavingsAccountTransaction automatic = newPosting(TODAY, false);
        when(this.account.getTransactions()).thenReturn(List.of(automatic));

        this.service.postInterest(command("'isPostInterestAsOn': false"));

        verifyPosted(null, false);
        verify(automatic, never()).updateExternalId(any());
    }

    @ParameterizedTest
    @CsvSource({ "0, false, 0, false", "0, true, 0, false", "0, true, 18, true", "0, false, 18, false", "5, false, 0, true" })
    void interestIsPostedOnlyWhenTheAccountHasARate(final BigDecimal rate, final boolean overdraft, final BigDecimal overdraftRate,
            final boolean posted) {
        when(this.account.getNominalAnnualInterestRate()).thenReturn(rate);
        when(this.account.allowOverdraft()).thenReturn(overdraft);
        when(this.account.getNominalAnnualInterestRateOverdraft()).thenReturn(overdraftRate);

        this.service.postInterest(this.account, false, null, false);

        if (posted) {
            verifyPosted(null, false);
            verify(this.mocks.get(SavingsAccountRepositoryWrapper.class)).saveAndFlush(this.account);
        } else {
            verifyNotPosted();
            verify(this.mocks.get(SavingsAccountRepositoryWrapper.class), never()).saveAndFlush(any());
        }
    }

    @ParameterizedTest
    @CsvSource({ "0, false, , false", "0, true, 0, false", "0, true, 18, true", "5, false, , true" })
    void theJobPostsOnlyForAccountsWithARateAndMarksTheNewPostings(final BigDecimal rate, final boolean overdraft,
            final BigDecimal overdraftRate, final boolean posted) {
        final SavingsAccountData data = mock(SavingsAccountData.class);
        when(data.getNominalAnnualInterestRate()).thenReturn(rate);
        when(data.isAllowOverdraft()).thenReturn(overdraft);
        when(data.getNominalAnnualInterestRateOverdraft()).thenReturn(overdraftRate);
        final SavingsAccountTransactionData old = jobTransaction(1L);
        final SavingsAccountTransactionData made = jobTransaction(null);
        when(data.getSavingsAccountTransactionData()).thenReturn(List.of(old, made));
        final SavingsAccountInterestPostingService job = this.mocks.get(SavingsAccountInterestPostingService.class);
        when(job.postInterest(any(), eq(TODAY), eq(false), anyBoolean(), any(), eq(TODAY), eq(false), eq(data))).thenReturn(data);

        assertThat(this.service.postInterest(data, true, TODAY, false)).isSameAs(data);

        if (posted) {
            verify(data).setNewSavingsAccountTransactionData(made);
            verify(data, never()).setNewSavingsAccountTransactionData(old);
            verify(data).setExistingTransactionIds(any());
        } else {
            verifyNoInteractions(job);
        }
    }

    private static SavingsAccountTransactionData jobTransaction(final Long id) {
        final SavingsAccountTransactionEnumData interest = mock(SavingsAccountTransactionEnumData.class);
        when(interest.getId()).thenReturn(3L);
        final SavingsAccountTransactionData made = mock(SavingsAccountTransactionData.class);
        when(made.getId()).thenReturn(id);
        when(made.getTransactionType()).thenReturn(interest);
        return made;
    }

    // ---- savings groups

    private GroupSavingsIndividualMonitoring inGroup() {
        final GroupSavingsIndividualMonitoring group = mock(GroupSavingsIndividualMonitoring.class);
        when(group.getId()).thenReturn(9L);
        when(group.getParentDeposit()).thenReturn(new BigDecimal("1000"));
        when(this.account.getGsim()).thenReturn(group);
        when(this.mocks.get(GSIMRepositoy.class).findById(9L)).thenReturn(Optional.of(group));
        return group;
    }

    @Test
    void depositsAndWithdrawalsOfAMemberMoveTheGroupTotal() {
        final GroupSavingsIndividualMonitoring group = inGroup();
        final SavingsAccountDomainService domain = this.mocks.get(SavingsAccountDomainService.class);
        when(domain.handleDeposit(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean(), anyBoolean()))
                .thenReturn(this.transaction);
        when(domain.handleWithdrawal(any(), any(), any(), any(), any(), any(), any(), anyBoolean())).thenReturn(this.transaction);

        this.service.deposit(ID, command(REPLACEMENT));
        verify(group).setParentDeposit(new BigDecimal("1080"));

        this.service.withdrawal(ID, command(REPLACEMENT));
        verify(group).setParentDeposit(new BigDecimal("920"));
    }

    // ---- undoing and adjusting

    @Test
    void aTransactionThatDoesNotExistCannotBeUndoneOrAdjusted() {
        assertThatThrownBy(() -> this.service.undoTransaction(ID, 1L, false))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
        assertThatThrownBy(() -> this.service.adjustSavingsTransaction(ID, 1L, command(REPLACEMENT)))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
    }

    @ParameterizedTest
    @CsvSource({ "true, false", "false, true" })
    void aTransactionThatBelongsToATransferCannotBeUndoneOrAdjustedHere(final boolean transfer, final boolean clientCharge) {
        when(this.transaction.isDeposit()).thenReturn(true);
        when(this.mocks.get(AccountTransfersReadPlatformService.class).isAccountTransfer(TXN_ID, PortfolioAccountType.SAVINGS))
                .thenReturn(transfer);
        when(this.mocks.get(ClientTransactionRepository.class).existsByFundingSavingsTransactionId(TXN_ID)).thenReturn(clientCharge);

        assertThatThrownBy(() -> this.service.undoTransaction(ID, TXN_ID, false)).isInstanceOf(PlatformServiceUnavailableException.class);
        assertThatThrownBy(() -> this.service.adjustSavingsTransaction(ID, TXN_ID, command(REPLACEMENT)))
                .isInstanceOf(PlatformServiceUnavailableException.class);

        verify(this.account, never()).undoTransaction(any());
        verifyNoInteractions(this.mocks.get(SavingsChannelLimitService.class));
    }

    @Test
    void undoingTheTransferItselfMayUndoItsSavingsSide() {
        when(this.mocks.get(AccountTransfersReadPlatformService.class).isAccountTransfer(TXN_ID, PortfolioAccountType.SAVINGS))
                .thenReturn(true);
        final SavingsAccountAssembler assembler = this.mocks.get(SavingsAccountAssembler.class);
        when(assembler.assembleFrom(ID, false)).thenReturn(this.account);

        this.service.undoTransaction(ID, TXN_ID, true);

        verify(this.account).undoTransaction(TXN_ID);
        verify(assembler, never()).assembleFromInUserScope(ID, false);
    }

    @Test
    void anAccountTypeWithFixedTransactionsRefusesUndoAndAdjustment() {
        when(this.transaction.isWithdrawal()).thenReturn(true);
        when(this.account.allowModify()).thenReturn(false);

        assertThatThrownBy(() -> this.service.undoTransaction(ID, TXN_ID, false)).isInstanceOf(PlatformServiceUnavailableException.class);
        assertThatThrownBy(() -> this.service.adjustSavingsTransaction(ID, TXN_ID, command(REPLACEMENT)))
                .isInstanceOf(PlatformServiceUnavailableException.class);

        verify(this.account, never()).undoTransaction(any());
    }

    @Test
    void onlyDepositsAndWithdrawalsThatStillStandCanBeAdjustedOnAnActiveAccount() {
        assertThatThrownBy(() -> this.service.adjustSavingsTransaction(ID, TXN_ID, command(REPLACEMENT)))
                .isInstanceOf(TransactionUpdateNotAllowedException.class);

        when(this.transaction.isDeposit()).thenReturn(true);
        when(this.transaction.isReversed()).thenReturn(true);
        assertThatThrownBy(() -> this.service.adjustSavingsTransaction(ID, TXN_ID, command(REPLACEMENT)))
                .isInstanceOf(TransactionUpdateNotAllowedException.class);

        when(this.transaction.isReversed()).thenReturn(false);
        when(this.account.isNotActive()).thenReturn(true);
        assertThatThrownBy(() -> this.service.adjustSavingsTransaction(ID, TXN_ID, command(REPLACEMENT)))
                .isInstanceOf(PlatformApiDataValidationException.class);

        verify(this.account, never()).undoTransaction(any());
    }

    @Test
    void undoingInAClosedPeriodPostsInterestAgainAndCountsHeldFunds() {
        when(this.transaction.isPostInterestCalculationRequired()).thenReturn(true);
        when(this.account.isBeforeLastPostingPeriod(TODAY.minusDays(3), false)).thenReturn(true);
        when(this.account.getOnHoldFunds()).thenReturn(BigDecimal.ONE);

        this.service.undoTransaction(ID, TXN_ID, false);

        verifyPosted(null, false);
        verifyNoInteractions(this.mocks.get(SavingsAccountInterestCalculationService.class));
        verify(this.mocks.get(DepositAccountOnHoldTransactionRepository.class))
                .findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(this.account);
    }

    @Test
    void undoingAWithdrawalUndoesItsOverdraftFeeButNothingElseOfTheReference() {
        when(this.transaction.isWithdrawal()).thenReturn(true);
        when(this.transaction.getRefNo()).thenReturn("ref-1");
        when(this.transaction.getSavingsAccount()).thenReturn(this.account);
        final SavingsAccountTransaction fee = saved(501L);
        when(fee.getSavingsAccount()).thenReturn(this.account);
        when(fee.isOverdraftFeeChargeAndNotReversed()).thenReturn(true);
        when(this.transactions.findByRefNo("ref-1")).thenReturn(List.of(this.transaction, fee));

        this.service.undoTransaction(ID, TXN_ID, false);

        verify(this.account).undoTransaction(TXN_ID);
        verify(this.account).undoTransaction(501L);
        verify(this.mocks.get(SavingsChannelLimitService.class)).release(501L);
    }

    @ParameterizedTest
    @CsvSource({ "2026-12-12, true", "2026-12-10, true", "2026-12-01, false" })
    void anAdjustmentPostsInterestAgainWhenTheOldOrTheNewDateIsInAClosedPeriod(final LocalDate closedPeriodDate, final boolean again) {
        when(this.transaction.isDeposit()).thenReturn(true);
        when(this.transaction.getTransactionDate()).thenReturn(LocalDate.of(2026, 12, 10));
        when(this.account.isBeforeLastPostingPeriod(closedPeriodDate, false)).thenReturn(true);
        when(this.account.getOnHoldFunds()).thenReturn(BigDecimal.ONE);
        final SavingsAccountTransaction replacement = saved(600L);
        when(this.account.deposit(any(), any(), anyBoolean(), any(), anyString())).thenReturn(replacement);

        assertThat(this.service.adjustSavingsTransaction(ID, TXN_ID, command(REPLACEMENT)).getResourceId()).isEqualTo(600L);

        if (again) {
            verifyPosted(null, false);
        } else {
            verifyNotPosted();
        }
        verify(this.mocks.get(DepositAccountOnHoldTransactionRepository.class))
                .findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(this.account);
        verify(replacement).updateExternalId(EXTERNAL_ID);
    }
}
