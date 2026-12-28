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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.PersistenceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormat;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.account.domain.AccountTransferDetailRepository;
import org.apache.fineract.portfolio.account.service.AccountNumberGenerator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountChargePaidBy;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountRepositoryWrapper;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareaccounts.serialization.ShareAccountDataSerializer;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProductRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The commands on a share account: what each saves, books, takes from or gives back to savings, and does to the
 * product's subscribed shares.
 */
class MicropayShareAccountCommandsTest {

    private static final Long ID = 8L;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final String NOTE = "'note': 'checked'";

    private final ServiceMocks mocks = new ServiceMocks();
    private MicropayShareAccountWritePlatformServiceJpaRepositoryImpl service;
    private ShareAccountDataSerializer serializer;
    private ShareAccountRepositoryWrapper accounts;
    private JournalEntryWritePlatformService journal;
    private SavingsAccountDomainService savingsDomain;
    private ShareAccount account;
    private ShareProduct product;
    private SavingsAccount savings;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("test", 6);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        this.service = this.mocks.build(MicropayShareAccountWritePlatformServiceJpaRepositoryImpl.class);
        this.serializer = this.mocks.get(ShareAccountDataSerializer.class);
        this.accounts = this.mocks.get(ShareAccountRepositoryWrapper.class);
        this.journal = this.mocks.get(JournalEntryWritePlatformService.class);
        this.savingsDomain = this.mocks.get(SavingsAccountDomainService.class);

        final MonetaryCurrency ugx = new MonetaryCurrency("UGX", 2, 1);
        final Office office = mock(Office.class);
        final Client client = mock(Client.class);
        when(client.getOffice()).thenReturn(office);
        this.savings = mock(SavingsAccount.class);
        when(this.savings.getId()).thenReturn(9L);
        when(this.savings.office()).thenReturn(office);
        when(this.savings.getClient()).thenReturn(client);
        when(this.savings.getCurrency()).thenReturn(ugx);
        when(this.savings.getWithdrawableBalance()).thenReturn(new BigDecimal("5000"));
        when(this.mocks.get(SavingsAccountAssembler.class).assembleFrom(9L, false)).thenReturn(this.savings);
        when(this.savingsDomain.handleDeposit(any(), any(), any(), any(), any(), anyBoolean(), anyBoolean(), anyBoolean()))
                .thenReturn(mock(SavingsAccountTransaction.class));
        when(this.savingsDomain.handleWithdrawal(any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(mock(SavingsAccountTransaction.class));

        this.product = mock(ShareProduct.class);
        when(this.product.getId()).thenReturn(3L);
        when(this.product.getAccountingType()).thenReturn(2);
        this.account = mock(ShareAccount.class);
        when(this.account.getId()).thenReturn(ID);
        when(this.account.getShareProduct()).thenReturn(this.product);
        when(this.account.getCurrency()).thenReturn(ugx);
        when(this.account.getClient()).thenReturn(client);
        when(this.account.getSavingsAccount()).thenReturn(this.savings);
        when(this.account.getAccountNumber()).thenReturn("SA1");
        when(this.account.getShareAccountTransaction(any())).thenAnswer(call -> call.getArgument(0));
        when(this.accounts.findOneInUserScope(ID)).thenReturn(this.account);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("test");
        ThreadLocalContextUtil.reset();
    }

    private static JsonCommand command(final String fields) {
        return ServiceMocks.command("{" + fields + "}", ID, null);
    }

    private static ShareAccountTransaction purchase(final long id, final long shares, final boolean fromSavings) {
        final ShareAccountTransaction purchase = new ShareAccountTransaction(TODAY, shares, BigDecimal.TEN);
        purchase.setUseSavings(fromSavings);
        ReflectionTestUtils.setField(purchase, "id", id);
        return purchase;
    }

    private static ShareAccountTransaction approved(final long id, final long shares, final boolean fromSavings) {
        final ShareAccountTransaction purchase = purchase(id, shares, fromSavings);
        purchase.approve();
        return purchase;
    }

    private static ShareAccountTransaction redemption(final long shares, final boolean toSavings) {
        final ShareAccountTransaction redemption = ShareAccountTransaction.createRedeemTransaction(TODAY, shares, BigDecimal.TEN);
        redemption.setUseSavings(toSavings);
        ReflectionTestUtils.setField(redemption, "id", 77L);
        return redemption;
    }

    private static Map<String, Object> changes(final String name, final Object value) {
        return new HashMap<>(Map.of(name, value));
    }

    private PaymentDetail paid() {
        final PaymentType type = mock(PaymentType.class);
        when(type.getId()).thenReturn(4L);
        final PaymentDetail detail = mock(PaymentDetail.class);
        when(detail.getPaymentType()).thenReturn(type);
        when(this.mocks.get(PaymentDetailWritePlatformService.class).createAndPersistPaymentDetail(any(), any())).thenAnswer(call -> {
            call.<Map<String, Object>>getArgument(1).put("receiptNumber", "R-7");
            return detail;
        });
        return detail;
    }

    /** The transactions of the last journal request. */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> booked() {
        final ArgumentCaptor<Map<String, Object>> request = ArgumentCaptor.forClass(Map.class);
        verify(this.journal, atLeastOnce()).createJournalEntriesForShares(request.capture());
        assertThat(request.getValue()).containsEntry("shareProductId", 3L).containsEntry("cashBasedAccountingEnabled", true)
                .containsEntry("currencyCode", "UGX");
        return (List<Map<String, Object>>) request.getValue().get("newTransactions");
    }

    @Test
    void anApplicationKeepsThePaymentDetailsAndGetsANumber() {
        final PaymentDetail detail = paid();
        final ShareAccountTransaction purchase = purchase(1L, 10, false);
        when(this.serializer.validateAndCreate(any())).thenReturn(this.account);
        when(this.account.getPendingForApprovalSharePurchaseTransactions()).thenReturn(Set.of(purchase));
        when(this.account.isAccountNumberRequiresAutoGeneration()).thenReturn(true);
        final AccountNumberFormat format = mock(AccountNumberFormat.class);
        when(this.mocks.get(AccountNumberFormatRepositoryWrapper.class).findByAccountType(any())).thenReturn(format);
        when(this.mocks.get(AccountNumberGenerator.class).generate(this.account, format)).thenReturn("SA0001");

        final CommandProcessingResult result = this.service.createShareAccount(command(""));

        assertThat(result.getResourceId()).isEqualTo(ID);
        assertThat(purchase.getPaymentDetail()).isSameAs(detail);
        verify(this.account).updateAccountNumber("SA0001");
        assertThat(booked()).singleElement().satisfies(t -> assertThat(t).containsEntry("paymentTypeId", 4L));
    }

    @Test
    void aChangedApplicationIsBookedAgain() {
        when(this.account.getPendingForApprovalSharePurchaseTransactions()).thenReturn(Set.of(purchase(2L, 10, false)));
        final Map<String, Object> changes = changes("reversalIds", new ArrayList<>(List.of(1L)));
        changes.put("externalId", "x");
        when(this.serializer.validateAndUpdate(any(), eq(this.account))).thenReturn(changes);

        final CommandProcessingResult result = this.service.updateShareAccount(ID, command(""));

        verify(this.journal).revertShareAccountJournalEntries(new ArrayList<>(List.of(1L)), TODAY);
        assertThat(booked()).hasSize(1);
        assertThat(result.getChanges()).containsOnlyKeys("externalId");
    }

    @Test
    void anUpdateThatChangesNothingBooksNothing() {
        this.service.updateShareAccount(ID, command(""));

        verify(this.accounts, never()).save(any());
        verifyNoInteractions(this.journal);
    }

    @Test
    void anApprovalSubscribesTheSharesAndTakesTheMoneyFromSavings() {
        when(this.serializer.validateAndApprove(any(), eq(this.account))).thenReturn(changes("status", 200));
        when(this.account.getShareAccountTransactions())
                .thenReturn(Set.of(approved(1L, 10, true), approved(2L, 5, false), redemption(3, true)));

        final CommandProcessingResult result = this.service.approveShareAccount(ID,
                command(NOTE + ", 'approvedDate': '2026-12-14', 'locale': 'en', 'dateFormat': 'yyyy-MM-dd'"));

        verify(this.product).addSubscribedShares(15L);
        verify(this.savingsDomain).handleWithdrawal(eq(this.savings), any(), eq(LocalDate.of(2026, 12, 14)), eq(new BigDecimal("100")),
                isNull(), any(), eq(false));
        assertThat(booked()).extracting(t -> t.get("id")).containsExactlyInAnyOrder(1L, 2L);
        assertThat(result.getChanges()).containsEntry("note", "checked");
    }

    @Test
    void undoingAnApprovalGivesBackTheSharesAndTheMoneyFromSavings() {
        final ShareAccountTransaction fromSavings = approved(1L, 10, true);
        final ShareAccountTransaction paidOtherwise = approved(2L, 5, false);
        final Set<ShareAccountTransaction> transactions = Set.of(fromSavings, paidOtherwise);
        when(this.account.getShareAccountTransactions()).thenReturn(transactions);
        when(this.account.getPendingForApprovalSharePurchaseTransactions()).thenReturn(transactions);
        when(this.serializer.validateAndUndoApprove(any(), eq(this.account))).thenAnswer(call -> {
            // as the serializer does, so the service has to pick the approved purchases before this
            transactions.forEach(ShareAccountTransaction::undoApprove);
            return changes("status", 100);
        });

        this.service.undoApproveShareAccount(ID, command(NOTE));

        verify(this.product).removeSubscribedShares(15L);
        verify(this.mocks.get(ShareProductRepositoryWrapper.class)).save(this.product);
        verify(this.savingsDomain).handleDeposit(eq(this.savings), any(), eq(TODAY), eq(new BigDecimal("100")), isNull(), eq(true),
                eq(true), eq(false));
        verify(this.mocks.get(AccountTransferDetailRepository.class)).saveAndFlush(any());
        verify(this.journal).revertShareAccountJournalEntries(any(), eq(TODAY));
        assertThat(booked()).hasSize(2);
    }

    @Test
    void undoingAnApprovalWithoutPurchasesLeavesTheProductAlone() {
        when(this.serializer.validateAndUndoApprove(any(), eq(this.account))).thenReturn(changes("status", 100));

        this.service.undoApproveShareAccount(ID, command(""));

        verify(this.product, never()).removeSubscribedShares(anyLong());
        verifyNoInteractions(this.savingsDomain, this.mocks.get(NoteRepository.class));
    }

    @Test
    void aRejectionBooksThePurchaseWithItsFee() {
        final ShareAccountTransaction rejected = mock(ShareAccountTransaction.class);
        when(rejected.isActive()).thenReturn(true);
        when(rejected.isPurchaseRejectedTransaction()).thenReturn(true);
        when(rejected.amount()).thenReturn(new BigDecimal("100"));
        when(rejected.chargeAmount()).thenReturn(new BigDecimal("5"));
        when(this.serializer.validateAndReject(any(), eq(this.account))).thenReturn(changes("status", 500));
        when(this.account.getShareAccountTransactions()).thenReturn(Set.of(rejected));

        this.service.rejectShareAccount(ID, command(NOTE));

        verify(this.mocks.get(NoteRepository.class)).save(any());
        assertThat(booked()).singleElement().satisfies(
                t -> assertThat(t).containsEntry("amount", new BigDecimal("105")).containsEntry("chargeAmount", new BigDecimal("5")));
    }

    @Test
    void anActivationBooksTheActivationCharges() {
        when(this.serializer.validateAndActivate(any(), eq(this.account))).thenReturn(changes("status", 300));
        when(this.account.getChargeTransactions()).thenReturn(Set.of(purchase(5L, 0, false)));

        this.service.activateShareAccount(ID, command(""));

        verify(this.accounts).save(this.account);
        assertThat(booked()).singleElement().satisfies(t -> assertThat(t).containsEntry("id", 5L));
    }

    @Test
    void anApplicationForMoreSharesKeepsThePaymentDetails() {
        final PaymentDetail detail = paid();
        final ShareAccountTransaction more = purchase(6L, 4, false);
        when(this.serializer.validateAndApplyAddtionalShares(any(), eq(this.account))).thenReturn(changes("additionalshares", more));

        final CommandProcessingResult result = this.service.applyAddtionalShares(ID, command(""));

        assertThat(more.getPaymentDetail()).isSameAs(detail);
        assertThat(result.getChanges()).containsEntry("additionalshares", 6L).containsEntry("receiptNumber", "R-7");
        assertThat(booked()).hasSize(1);
    }

    @Test
    void moreSharesAreSubscribedAndPaidForWhenApprovedAndOnlyBookedWhenRejected() {
        final ShareAccountTransaction more = approved(6L, 4, true);
        when(this.account.retrievePurchasedShares(6L)).thenReturn(more);
        when(this.serializer.validateAndRejectAddtionalShares(any(), eq(this.account)))
                .thenReturn(changes("requestedShares", new ArrayList<>(List.of(6L))));
        when(this.serializer.validateAndApproveAddtionalShares(any(), eq(this.account)))
                .thenReturn(changes("requestedShares", new ArrayList<>(List.of(6L))));

        this.service.rejectAdditionalShares(ID, command(""));
        assertThat(booked()).hasSize(1);
        verify(this.product, never()).addSubscribedShares(any());
        verifyNoInteractions(this.savingsDomain);

        this.service.approveAdditionalShares(ID, command(""));
        verify(this.product).addSubscribedShares(4L);
        verify(this.savingsDomain).handleWithdrawal(eq(this.savings), any(), eq(TODAY), eq(new BigDecimal("40")), isNull(), any(),
                eq(false));
    }

    static Stream<BiFunction<MicropayShareAccountCommandsTest, ShareAccountTransaction, CommandProcessingResult>> payouts() {
        return Stream.of((test, transaction) -> {
            when(test.serializer.validateAndRedeemShares(any(), any())).thenReturn(changes("requestedShares", transaction));
            return test.service.redeemShares(ID, command(""));
        }, (test, transaction) -> {
            when(test.serializer.validateAndClose(any(), any())).thenReturn(changes("requestedShares", transaction));
            return test.service.closeShareAccount(ID, command(NOTE));
        });
    }

    @ParameterizedTest
    @MethodSource("payouts")
    void redeemingAndClosingFreeTheSharesAndPayTheRestAfterTheFeeIntoSavings(
            final BiFunction<MicropayShareAccountCommandsTest, ShareAccountTransaction, CommandProcessingResult> payout) {
        final PaymentDetail detail = paid();
        final ShareAccountTransaction redemption = redemption(6, true);
        ReflectionTestUtils.setField(redemption, "chargeAmount", new BigDecimal("5"));
        ReflectionTestUtils.setField(redemption, "amountPaid", new BigDecimal("55"));

        final CommandProcessingResult result = payout.apply(this, redemption);

        verify(this.product).removeSubscribedShares(6L);
        verify(this.savingsDomain).handleDeposit(eq(this.savings), any(), eq(TODAY), eq(redemption.amountDue()), isNull(), eq(true),
                eq(true), eq(false));
        assertThat(redemption.getPaymentDetail()).isSameAs(detail);
        assertThat(booked()).singleElement().satisfies(t -> assertThat(t).containsEntry("amount", redemption.amount())
                .containsEntry("chargeAmount", new BigDecimal("5")).containsEntry("useSavings", true));
        assertThat(result.getChanges()).containsEntry("requestedShares", 77L).containsEntry("receiptNumber", "R-7");
    }

    /** Every command on an existing account. */
    private Stream<BiFunction<Long, JsonCommand, CommandProcessingResult>> commands() {
        return Stream.of(this.service::updateShareAccount, this.service::applyAddtionalShares, this.service::approveShareAccount,
                this.service::rejectShareAccount, this.service::undoApproveShareAccount, this.service::activateShareAccount,
                this.service::approveAdditionalShares, this.service::rejectAdditionalShares, this.service::redeemShares,
                this.service::closeShareAccount);
    }

    @Test
    void anAccountOfAnotherBranchCannotBeWorkedOn() {
        when(this.accounts.findOneInUserScope(ID)).thenThrow(new NoAuthorizationException("other branch"));

        assertThat(commands()).hasSize(10)
                .allSatisfy(c -> assertThatThrownBy(() -> c.apply(ID, command(""))).isInstanceOf(NoAuthorizationException.class));

        verifyNoInteractions(this.serializer, this.journal, this.savingsDomain);
    }

    @Test
    void aDatabaseRefusalIsReportedAsADataIntegrityProblem() {
        when(this.accounts.findOneInUserScope(ID)).thenThrow(new DataIntegrityViolationException("constraint"));
        doThrow(new DataIntegrityViolationException("constraint")).when(this.accounts).saveAndFlush(any());
        when(this.serializer.validateAndCreate(any())).thenReturn(this.account);

        assertThat(commands()).allSatisfy(c -> assertThatThrownBy(() -> c.apply(ID, command("")))
                .hasStackTraceContaining("Unknown data integrity issue"));
        assertThatThrownBy(() -> this.service.createShareAccount(command(""))).hasStackTraceContaining("Unknown data integrity issue");
    }

    private static String codeOf(final org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        return org.assertj.core.api.Assertions.catchThrowableOfType(GeneralPlatformDomainRuleException.class, call)
                .getGlobalisationMessageCode();
    }

    @Test
    void sharesCannotBePaidFromSavingsWithoutALinkedAccountOrEnoughMoney() {
        when(this.serializer.validateAndApprove(any(), eq(this.account))).thenReturn(changes("status", 200));
        when(this.account.getShareAccountTransactions()).thenReturn(Set.of(approved(1L, 10, true)));
        when(this.savings.getWithdrawableBalance()).thenReturn(new BigDecimal("99"));
        assertThat(codeOf(() -> this.service.approveShareAccount(ID, command(NOTE))))
                .isEqualTo("error.msg.shareaccount.insufficient.available.balance.on.linked.savings");

        when(this.savings.getId()).thenReturn(null);
        assertThat(codeOf(() -> this.service.approveShareAccount(ID, command(NOTE))))
                .isEqualTo("error.msg.shareaccount.useSavings.requires.linked.savings");
        when(this.account.getSavingsAccount()).thenReturn(null);
        assertThat(codeOf(() -> this.service.approveShareAccount(ID, command(NOTE))))
                .isEqualTo("error.msg.shareaccount.useSavings.requires.linked.savings");

        verifyNoInteractions(this.savingsDomain, this.journal);
    }

    @Test
    void anApprovalWithoutADateTakesTheExactBalanceOnTheBusinessDate() {
        when(this.serializer.validateAndApprove(any(), eq(this.account))).thenReturn(changes("status", 200));
        when(this.account.getShareAccountTransactions()).thenReturn(Set.of(approved(1L, 10, true)));
        when(this.account.getAccountNumber()).thenReturn(null);
        when(this.savings.getWithdrawableBalance()).thenReturn(new BigDecimal("100"));

        this.service.approveShareAccount(ID, command("'note': ' '"));

        verify(this.savingsDomain).handleWithdrawal(eq(this.savings), any(), eq(TODAY), eq(new BigDecimal("100")), isNull(), any(),
                eq(false));
    }

    @ParameterizedTest
    @MethodSource("payouts")
    void aPayoutIntoSavingsNeedsALinkedAccount(
            final BiFunction<MicropayShareAccountCommandsTest, ShareAccountTransaction, CommandProcessingResult> payout) {
        when(this.account.getSavingsAccount()).thenReturn(null);

        assertThat(codeOf(() -> payout.apply(this, redemption(6, true))))
                .isEqualTo("error.msg.shareaccount.useSavings.requires.linked.savings");

        verifyNoInteractions(this.savingsDomain, this.journal);
    }

    @ParameterizedTest
    @MethodSource("payouts")
    void aPayoutInCashLeavesSavingsAlone(
            final BiFunction<MicropayShareAccountCommandsTest, ShareAccountTransaction, CommandProcessingResult> payout) {
        payout.apply(this, redemption(6, false));

        verify(this.product).removeSubscribedShares(6L);
        verifyNoInteractions(this.savingsDomain);
        assertThat(booked()).singleElement().satisfies(t -> assertThat(t).containsEntry("useSavings", false));
    }

    @Test
    void aRequestThatChangesNothingSavesAndBooksNothing() {
        assertThat(List.<BiFunction<Long, JsonCommand, CommandProcessingResult>>of(this.service::applyAddtionalShares,
                this.service::approveAdditionalShares, this.service::rejectAdditionalShares, this.service::redeemShares,
                this.service::closeShareAccount)).allSatisfy(c -> assertThat(c.apply(ID, command(NOTE)).getResourceId()).isEqualTo(ID));

        verify(this.accounts, never()).save(any());
        verify(this.accounts, never()).saveAndFlush(any());
        verifyNoInteractions(this.journal, this.savingsDomain, this.mocks.get(NoteRepository.class));
    }

    @Test
    void changesWithoutRequestedSharesAreSavedButNotBooked() {
        when(this.serializer.validateAndUpdate(any(), eq(this.account))).thenReturn(changes("externalId", "x"));
        when(this.serializer.validateAndApproveAddtionalShares(any(), eq(this.account))).thenReturn(changes("externalId", "x"));
        when(this.serializer.validateAndRejectAddtionalShares(any(), eq(this.account))).thenReturn(changes("externalId", "x"));

        this.service.updateShareAccount(ID, command(""));
        this.service.approveAdditionalShares(ID, command(""));
        this.service.rejectAdditionalShares(ID, command(""));

        verify(this.accounts, org.mockito.Mockito.times(3)).save(this.account);
        verify(this.product, never()).addSubscribedShares(any());
        verifyNoInteractions(this.journal);
    }

    @Test
    void theChargesPaidWithAPurchaseAreBookedOneByOne() {
        final ShareAccountTransaction activation = purchase(5L, 0, false);
        final ShareAccountChargePaidBy paid = mock(ShareAccountChargePaidBy.class);
        when(paid.getChargeId()).thenReturn(11L);
        when(paid.getShareChargeId()).thenReturn(12L);
        when(paid.getAmount()).thenReturn(new BigDecimal("7"));
        activation.addShareAccountChargePaidBy(paid);
        when(this.account.getChargeTransactions()).thenReturn(Set.of(activation));

        this.service.activateShareAccount(ID, command(""));

        assertThat(booked()).singleElement().satisfies(t -> assertThat(t).containsEntry("chargesPaid",
                List.of(Map.of("chargeId", 11L, "sharesChargeId", 12L, "amount", new BigDecimal("7")))));
    }

    @Test
    void aRejectionLeavesOutChargesAndInactivePurchases() {
        final ShareAccountTransaction rejected = mock(ShareAccountTransaction.class);
        when(rejected.isActive()).thenReturn(true);
        when(rejected.isPurchaseRejectedTransaction()).thenReturn(true);
        when(rejected.amount()).thenReturn(new BigDecimal("100"));
        final ShareAccountTransaction charge = mock(ShareAccountTransaction.class);
        when(charge.isActive()).thenReturn(true);
        when(charge.isChargeTransaction()).thenReturn(true);
        when(this.account.getShareAccountTransactions()).thenReturn(Set.of(rejected, charge, mock(ShareAccountTransaction.class)));

        this.service.rejectShareAccount(ID, command(NOTE));

        assertThat(booked()).singleElement().satisfies(t -> assertThat(t).containsEntry("amount", new BigDecimal("100")));
        verifyNoInteractions(this.mocks.get(NoteRepository.class));
    }

    @Test
    void aPersistenceFailureOnCreateAndUpdateIsReportedAsADataIntegrityProblem() {
        final PersistenceException failure = new PersistenceException("flush", new IllegalStateException("constraint"));
        when(this.serializer.validateAndCreate(any())).thenThrow(failure);
        when(this.serializer.validateAndUpdate(any(), any())).thenThrow(failure);

        assertThatThrownBy(() -> this.service.createShareAccount(command(""))).hasStackTraceContaining("Unknown data integrity issue");
        assertThatThrownBy(() -> this.service.updateShareAccount(ID, command(""))).hasStackTraceContaining("Unknown data integrity issue");
    }
}
