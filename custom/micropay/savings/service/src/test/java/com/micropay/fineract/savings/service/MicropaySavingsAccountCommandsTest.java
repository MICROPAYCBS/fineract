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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.exception.PlatformServiceUnavailableException;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.savings.SavingsActivateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.savings.SavingsCloseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.AccountTransferStandingInstruction;
import org.apache.fineract.portfolio.account.domain.StandingInstructionRepository;
import org.apache.fineract.portfolio.account.domain.StandingInstructionStatus;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientTransactionRepository;
import org.apache.fineract.portfolio.client.exception.ClientNotActiveException;
import org.apache.fineract.portfolio.group.domain.Group;
import org.apache.fineract.portfolio.group.exception.GroupNotActiveException;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.savings.SavingsTransactionBooleanValues;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.GSIMRepositoy;
import org.apache.fineract.portfolio.savings.domain.GroupSavingsIndividualMonitoring;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountCharge;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChargeRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountSummary;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.exception.InsufficientAccountBalanceException;
import org.apache.fineract.portfolio.savings.exception.PostInterestClosingDateException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountClosingNotAllowedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountTransactionNotFoundException;
import org.apache.fineract.portfolio.savings.exception.SavingsOfficerAssignmentException;
import org.apache.fineract.portfolio.savings.exception.SavingsOfficerUnassignmentException;
import org.apache.fineract.portfolio.savings.service.SavingsAccountActivationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestService;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * The commands on a savings account besides deposits, withdrawals and adjustments: opening and closing, charges,
 * blocks, holds, the officer, branch transfers and the dormancy jobs.
 */
class MicropaySavingsAccountCommandsTest {

    private static final long ID = 42L;
    private static final long CHARGE_ID = 7L;
    private static final long TXN_ID = 500L;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final String FORMAT = "'locale': 'en', 'dateFormat': 'yyyy-MM-dd'";
    private static final MonetaryCurrency UGX = new MonetaryCurrency("UGX", 0, 0);

    private final ServiceMocks mocks = new ServiceMocks();
    private MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl service;
    private SavingsAccount account;
    private SavingsAccountSummary summary;
    private SavingsAccountTransaction transaction;
    private Office office;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("test", 6);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        this.service = this.mocks.build(MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl.class);

        this.office = mock(Office.class);
        when(this.office.getHierarchy()).thenReturn(".5.");
        this.summary = mock(SavingsAccountSummary.class);
        this.account = account(ID);
        this.transaction = transaction(TXN_ID);
        when(this.mocks.get(SavingsAccountTransactionRepository.class).findOneByIdAndSavingsAccountId(TXN_ID, ID))
                .thenReturn(this.transaction);
        when(this.mocks.get(ExternalIdFactory.class).createFromCommand(any(), eq("externalId"))).thenReturn(new ExternalId("ext-1"));
        when(this.mocks.get(ConfigurationDomainService.class).allowTransactionsOnHolidayEnabled()).thenReturn(true);
        when(this.mocks.get(ConfigurationDomainService.class).allowTransactionsOnNonWorkingDayEnabled()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("test");
        ThreadLocalContextUtil.reset();
    }

    private SavingsAccount account(final long id) {
        final SavingsAccount made = mock(SavingsAccount.class);
        when(made.getId()).thenReturn(id);
        when(made.officeId()).thenReturn(5L);
        when(made.office()).thenReturn(this.office);
        when(made.getCurrency()).thenReturn(UGX);
        when(made.getSummary()).thenReturn(this.summary);
        when(made.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(made.getAccountBalance()).thenReturn(new BigDecimal("900"));
        when(this.mocks.get(SavingsAccountAssembler.class).assembleFrom(id, false)).thenReturn(made);
        when(this.mocks.get(SavingsAccountAssembler.class).assembleFromInUserScope(id, false)).thenReturn(made);
        when(this.mocks.get(SavingsAccountAssembler.class).assembleForTellerTransaction(id, false)).thenReturn(made);
        return made;
    }

    private static SavingsAccountTransaction transaction(final long id) {
        final SavingsAccountTransaction made = mock(SavingsAccountTransaction.class);
        when(made.getId()).thenReturn(id);
        when(made.getTransactionDate()).thenReturn(TODAY.minusDays(3));
        when(made.getAmount()).thenReturn(new BigDecimal("100"));
        return made;
    }

    private static JsonCommand command(final String fields) {
        return ServiceMocks.command("{" + (fields.isEmpty() ? "" : fields + ", ") + FORMAT + "}", CHARGE_ID, ID);
    }

    private void verifySaved() {
        verify(this.mocks.get(SavingsAccountRepositoryWrapper.class)).saveAndFlush(this.account);
    }

    private void verifyJournalEntries() {
        verify(this.mocks.get(SavingsAccountDomainService.class)).postJournalEntries(eq(this.account), any(), any(), eq(false));
    }

    // ---- activation

    @Test
    void activationDepositsTheOpeningBalanceAndPostsItsEntries() {
        when(this.account.activate(any(), any())).thenReturn(new HashMap<>(Map.of("status", 300)));
        when(this.account.activateWithBalance()).thenReturn(Money.of(UGX, new BigDecimal("500")));
        when(this.account.getActivationDate()).thenReturn(TODAY);

        final CommandProcessingResult result = this.service.activate(ID, command(""));

        verify(this.mocks.get(SavingsAccountDomainService.class)).handleDeposit(eq(this.account), any(), eq(TODAY),
                eq(new BigDecimal("500")), isNull(), eq(false), eq(false), eq(false));
        verify(this.mocks.get(SavingsAccountActivationService.class)).processAccountUponActivation(eq(this.account), anyBoolean(), any());
        verify(this.account).validateAccountBalanceConstraints(any(), isNull(), eq(false));
        verifySaved();
        verifyJournalEntries();
        verify(this.mocks.get(BusinessEventNotifierService.class)).notifyPostBusinessEvent(any(SavingsActivateBusinessEvent.class));
        assertThat(result.getSavingsId()).isEqualTo(ID);
        assertThat(result.getOfficeId()).isEqualTo(5L);
    }

    @Test
    void activationWithoutAnOpeningBalanceDepositsNothingButCountsHeldFunds() {
        when(this.account.activate(any(), any())).thenReturn(new HashMap<>(Map.of("status", 300)));
        when(this.account.activateWithBalance()).thenReturn(Money.zero(UGX));
        when(this.account.getOnHoldFunds()).thenReturn(BigDecimal.TEN);

        this.service.activate(ID, command(""));

        verify(this.mocks.get(SavingsAccountDomainService.class), never()).handleDeposit(any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), anyBoolean());
        verify(this.mocks.get(DepositAccountOnHoldTransactionRepository.class))
                .findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(this.account);
    }

    @Test
    void accountsOfInactiveClientsAndGroupsAreRefused() {
        final Client client = mock(Client.class);
        when(client.isNotActive()).thenReturn(true);
        when(this.account.getClient()).thenReturn(client);
        assertThatThrownBy(() -> this.service.activate(ID, command(""))).isInstanceOf(ClientNotActiveException.class);

        final Group group = mock(Group.class);
        when(group.isNotActive()).thenReturn(true);
        when(this.account.getClient()).thenReturn(null);
        when(this.account.group()).thenReturn(group);
        assertThatThrownBy(() -> this.service.activate(ID, command(""))).isInstanceOf(GroupNotActiveException.class);

        verify(this.account, never()).activate(any(), any());
    }

    // ---- group savings

    private GroupSavingsIndividualMonitoring groupOf(final SavingsAccount... members) {
        final GroupSavingsIndividualMonitoring parent = mock(GroupSavingsIndividualMonitoring.class);
        when(parent.getChildAccountsCount()).thenReturn(2L);
        when(this.mocks.get(GSIMRepositoy.class).findById(9L)).thenReturn(Optional.of(parent));
        when(this.mocks.get(SavingsAccountRepositoryWrapper.class).findByGsimId(9L)).thenReturn(List.of(members));
        return parent;
    }

    @Test
    void theGroupBecomesActiveWithItsLastMember() {
        final SavingsAccount second = account(43L);
        final GroupSavingsIndividualMonitoring parent = groupOf(this.account, second);

        this.service.gsimActivate(9L, command(""));

        verify(this.account).activate(any(), any());
        verify(second).activate(any(), any());
        verify(parent, times(1)).setSavingsStatus(SavingsAccountStatusType.ACTIVE.getValue());
        verify(this.mocks.get(GSIMRepositoy.class)).save(parent);
    }

    @Test
    void theGroupIsClosedWithItsLastMember() {
        final SavingsAccount second = account(43L);
        final GroupSavingsIndividualMonitoring parent = groupOf(this.account, second);

        this.service.bulkGSIMClose(9L, command("'closedOnDate': '2026-12-15'"));

        verify(second).close(any(), any());
        verify(parent, times(1)).setSavingsStatus(SavingsAccountStatusType.CLOSED.getValue());
    }

    @Test
    void aGroupWithMembersLeftToCloseStaysOpen() {
        final GroupSavingsIndividualMonitoring parent = groupOf(this.account);

        this.service.bulkGSIMClose(9L, command("'closedOnDate': '2026-12-15'"));

        verify(parent, never()).setSavingsStatus(any());
    }

    @Test
    void aGroupDepositGoesToEachMember() {
        final SavingsAccount second = account(43L);
        when(this.mocks.get(SavingsAccountDomainService.class).handleDeposit(any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), anyBoolean())).thenReturn(this.transaction);

        this.service.gsimDeposit(9L,
                command("'savingsArray': [{'childAccountId': 42, 'transactionAmount': 10, 'transactionDate': " + "'2026-12-15', " + FORMAT
                        + "}, {'childAccountId': '43', 'transactionAmount': 20, 'transactionDate': '2026-12-15', " + FORMAT + "}]"));

        verify(this.mocks.get(SavingsAccountDomainService.class)).handleDeposit(eq(this.account), any(), eq(TODAY), any(),
                eq(new BigDecimal("10")), any(), anyBoolean(), anyBoolean(), anyBoolean());
        verify(this.mocks.get(SavingsAccountDomainService.class)).handleDeposit(eq(second), any(), eq(TODAY), any(),
                eq(new BigDecimal("20")), any(), anyBoolean(), anyBoolean(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "'savingsArray': null", "'savingsArray': []", "'savingsArray': 5", "'savingsArray': [5]",
            "'savingsArray': [{}]", "'savingsArray': [{'childAccountId': null}]", "'savingsArray': [{'childAccountId': 'abc'}]",
            "'savingsArray': [{'childAccountId': {}}]" })
    void aMalformedGroupDepositIsAValidationError(final String fields) {
        assertThatThrownBy(() -> this.service.gsimDeposit(9L, command(fields))).isInstanceOf(PlatformApiDataValidationException.class);

        verifyNoInteractions(this.mocks.get(SavingsAccountDomainService.class));
    }

    // ---- forced withdrawal

    private SavingsTransactionBooleanValues forceWithdraw(final String fields) {
        final SavingsAccountDomainService domain = this.mocks.get(SavingsAccountDomainService.class);
        when(domain.handleWithdrawal(any(), any(), any(), any(), any(), any(), any(), anyBoolean())).thenReturn(this.transaction);

        this.service.forceWithdrawal(ID, command("'transactionDate': '2026-12-15', 'transactionAmount': 250" + fields));

        final ArgumentCaptor<SavingsTransactionBooleanValues> flags = ArgumentCaptor.forClass(SavingsTransactionBooleanValues.class);
        verify(domain).handleWithdrawal(eq(this.account), any(), eq(TODAY), any(), eq(new BigDecimal("250")), any(), flags.capture(),
                eq(false));
        return flags.getValue();
    }

    @Test
    void aForcedWithdrawalIsMarkedAsForcedAndTakesTheFee() {
        final SavingsTransactionBooleanValues flags = forceWithdraw(", 'note': 'court order'");

        assertThat(flags.isForceWithdrawal()).isTrue();
        assertThat(flags.isApplyWithdrawFee()).isTrue();
        assertThat(flags.isAccountTransfer()).isFalse();
        verify(this.transaction).updateExternalId(new ExternalId("ext-1"));
        verify(this.mocks.get(NoteRepository.class)).save(any());
    }

    @Test
    void aForcedWithdrawalOfAMemberLowersTheGroupTotal() {
        final GroupSavingsIndividualMonitoring parent = groupOf(this.account);
        when(parent.getId()).thenReturn(9L);
        when(parent.getParentDeposit()).thenReturn(new BigDecimal("1000"));
        when(this.account.getGsim()).thenReturn(parent);

        forceWithdraw("");

        verify(parent).setParentDeposit(new BigDecimal("750"));
        verifyNoInteractions(this.mocks.get(NoteRepository.class));
    }

    // ---- closing

    private static String closing(final String fields) {
        return "'closedOnDate': '2026-12-15'" + fields;
    }

    @Test
    void anAccountLinkedToAnActiveLoanCannotBeClosed() {
        when(this.mocks.get(AccountAssociationsReadPlatformService.class).isLinkedWithAnyActiveAccount(ID)).thenReturn(true);

        assertThatThrownBy(() -> this.service.close(ID, command(closing("")))).isInstanceOf(SavingsAccountClosingNotAllowedException.class);

        verify(this.account, never()).close(any(), any());
    }

    @Test
    void closingPaysOutTheBalanceWithoutAFeeAndStopsStandingInstructions() {
        when(this.summary.getAccountBalance(UGX)).thenReturn(Money.of(UGX, new BigDecimal("900")));
        when(this.summary.getAccountBalance()).thenReturn(new BigDecimal("900"));
        when(this.account.close(any(), any())).thenReturn(Map.of("status", 600));
        when(this.account.isClosed()).thenReturn(true);
        final AccountTransferStandingInstruction instruction = mock(AccountTransferStandingInstruction.class);
        when(this.mocks.get(StandingInstructionRepository.class).findBySavingsAccountAndStatus(this.account,
                StandingInstructionStatus.ACTIVE.getValue())).thenReturn(List.of(instruction));

        final CommandProcessingResult result = this.service.close(ID,
                command(closing(", 'withdrawBalance': true, 'note': 'moved abroad'")));

        final ArgumentCaptor<SavingsTransactionBooleanValues> flags = ArgumentCaptor.forClass(SavingsTransactionBooleanValues.class);
        verify(this.mocks.get(SavingsAccountDomainService.class)).handleWithdrawal(eq(this.account), any(), eq(TODAY),
                eq(new BigDecimal("900")), any(), flags.capture(), eq(false));
        assertThat(flags.getValue().isApplyWithdrawFee()).isFalse();
        assertThat(flags.getValue().isExceptionForBalanceCheck()).isTrue();
        verify(instruction).updateStatus(StandingInstructionStatus.DISABLED.getValue());
        verify(this.mocks.get(StandingInstructionRepository.class)).save(instruction);
        verify(this.mocks.get(NoteRepository.class)).save(any());
        verify(this.mocks.get(BusinessEventNotifierService.class)).notifyPostBusinessEvent(any(SavingsCloseBusinessEvent.class));
        assertThat(result.getChanges()).containsEntry("status", 600).containsEntry("note", "moved abroad");
    }

    @Test
    void anEmptyAccountIsClosedWithoutAWithdrawal() {
        when(this.summary.getAccountBalance(UGX)).thenReturn(Money.zero(UGX));

        this.service.close(ID, command(closing(", 'withdrawBalance': true")));

        verify(this.account).close(any(), any());
        verifyNoInteractions(this.mocks.get(SavingsAccountDomainService.class));
    }

    @Test
    void closingWithInterestNeedsAPostingOnTheClosingDate() {
        final String fields = closing(", 'postInterestValidationOnClosure': true");
        when(this.transaction.isInterestPosting()).thenReturn(true);
        when(this.transaction.isNotReversed()).thenReturn(true);
        when(this.account.getTransactions()).thenReturn(List.of(this.transaction));

        assertThatThrownBy(() -> this.service.close(ID, command(fields))).isInstanceOf(PostInterestClosingDateException.class);
        verify(this.account, never()).close(any(), any());

        when(this.transaction.getTransactionDate()).thenReturn(TODAY);
        this.service.close(ID, command(fields));
        verify(this.account).close(any(), any());
    }

    // ---- moving the account to another branch

    @Test
    void aBranchTransferIsStartedOnlyAfterTheLastTransaction() {
        when(this.account.getTransactions()).thenReturn(List.of(this.transaction));

        assertThatThrownBy(() -> this.service.initiateSavingsTransfer(this.account, TODAY.minusDays(4)))
                .isInstanceOf(GeneralPlatformDomainRuleException.class);

        when(this.transaction.getSubmittedOnDate()).thenReturn(TODAY.minusDays(3));
        assertThatThrownBy(() -> this.service.initiateSavingsTransfer(this.account, TODAY.minusDays(3)))
                .isInstanceOf(GeneralPlatformDomainRuleException.class);
        verify(this.account, never()).setStatus(any());

        final SavingsAccountTransaction started = this.service.initiateSavingsTransfer(this.account, TODAY);

        assertThat(started.getTransactionDate()).isEqualTo(TODAY);
        verify(this.account).addTransaction(started);
        verify(this.account).setStatus(SavingsAccountStatusType.TRANSFER_IN_PROGRESS.getValue());
        verify(this.mocks.get(SavingsAccountTransactionRepository.class)).save(started);
        verifySaved();
        verifyJournalEntries();
    }

    @Test
    void aWithdrawnTransferMakesTheAccountActiveAgain() {
        final SavingsAccountTransaction withdrawn = this.service.withdrawSavingsTransfer(this.account, TODAY);

        verify(this.account).addTransaction(withdrawn);
        verify(this.account).setStatus(SavingsAccountStatusType.ACTIVE.getValue());
        verifySaved();
        verifyJournalEntries();
    }

    @Test
    void aRejectedTransferPutsTheAccountOnHold() {
        this.service.rejectSavingsTransfer(this.account);

        verify(this.account).setStatus(SavingsAccountStatusType.TRANSFER_ON_HOLD.getValue());
        verify(this.mocks.get(SavingsAccountRepositoryWrapper.class)).save(this.account);
    }

    @Test
    void anAcceptedTransferIsBookedInTheNewBranchWithItsOfficer() {
        final Office newOffice = mock(Office.class);
        final Staff officer = mock(Staff.class);

        final SavingsAccountTransaction accepted = this.service.acceptSavingsTransfer(this.account, TODAY, newOffice, officer);

        verify(this.account).addTransaction(accepted);
        verify(this.account).setStatus(SavingsAccountStatusType.ACTIVE.getValue());
        verify(this.account).reassignSavingsOfficer(officer, TODAY);
        verifyJournalEntries();
    }

    @Test
    void anAcceptedTransferWithoutAnOfficerLeavesTheOfficerAlone() {
        this.service.acceptSavingsTransfer(this.account, TODAY, mock(Office.class), null);

        verify(this.account, never()).reassignSavingsOfficer(any(), any());
    }

    // ---- adding, changing, waiving and removing charges

    private Charge definition(final ChargeTimeType time, final String amount) {
        final Charge charge = mock(Charge.class);
        when(charge.getChargeTimeType()).thenReturn(time.getValue());
        when(charge.getChargeCalculation()).thenReturn(ChargeCalculationType.FLAT.getValue());
        when(charge.getAmount()).thenReturn(new BigDecimal(amount));
        when(charge.isActive()).thenReturn(true);
        when(this.mocks.get(ChargeRepositoryWrapper.class).findOneWithNotFoundDetection(3L)).thenReturn(charge);
        return charge;
    }

    private SavingsAccountCharge addCharge(final String fields) {
        this.service.addSavingsAccountCharge(command("'chargeId': 3" + fields));
        final ArgumentCaptor<SavingsAccountCharge> added = ArgumentCaptor.forClass(SavingsAccountCharge.class);
        verify(this.account).addCharge(any(), added.capture(), any());
        verify(this.mocks.get(SavingsAccountChargeRepositoryWrapper.class)).save(added.getValue());
        verifySaved();
        return added.getValue();
    }

    @Test
    void aDatedChargeIsAdded() {
        definition(ChargeTimeType.SPECIFIED_DUE_DATE, "10");

        final SavingsAccountCharge added = addCharge(", 'amount': 25, 'dueDate': '2026-12-20'");

        assertThat(added.getDueDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(added.amount()).isEqualByComparingTo("25");
    }

    @Test
    void aWithdrawalFeeWithFreeWithdrawalsStartsItsCountAtZero() {
        final Charge fee = definition(ChargeTimeType.WITHDRAWAL_FEE, "10");
        when(fee.isEnableFreeWithdrawal()).thenReturn(true);

        assertThat(addCharge(", 'amount': 25").getFreeWithdrawalCount()).isZero();
    }

    @Test
    void aWithdrawalFeeCannotHaveADueDateAndAChargeCannotRoundToZero() {
        definition(ChargeTimeType.WITHDRAWAL_FEE, "10");
        assertRefused(() -> this.service.addSavingsAccountCharge(command("'chargeId': 3, 'amount': 25, 'dueDate': '2026-12-20'")),
                "charge.due.date.is.invalid.for");

        definition(ChargeTimeType.SPECIFIED_DUE_DATE, "10");
        assertRefused(() -> this.service.addSavingsAccountCharge(command("'chargeId': 3, 'amount': 0.2, 'dueDate': '2026-12-20'")),
                "charge.amount.rounded.to.zero");
        verify(this.account, never()).addCharge(any(), any(), any());
    }

    private void closedDays(final boolean holiday, final boolean workingDay) {
        when(this.mocks.get(ConfigurationDomainService.class).allowTransactionsOnHolidayEnabled()).thenReturn(false);
        when(this.mocks.get(ConfigurationDomainService.class).allowTransactionsOnNonWorkingDayEnabled()).thenReturn(false);
        when(this.mocks.get(HolidayRepositoryWrapper.class).isHoliday(eq(5L), any())).thenReturn(holiday);
        when(this.mocks.get(WorkingDaysRepositoryWrapper.class).isWorkingDay(any())).thenReturn(workingDay);
    }

    @ParameterizedTest
    @CsvSource({ "true, true, on.holiday", "false, false, nonworking.day" })
    void aChargeCannotFallDueOrBePaidOnAClosedDay(final boolean holiday, final boolean workingDay, final String code) {
        definition(ChargeTimeType.SPECIFIED_DUE_DATE, "10");
        final SavingsAccountCharge charge = charge();
        closedDays(holiday, workingDay);

        assertRefused(() -> this.service.addSavingsAccountCharge(command("'chargeId': 3, 'amount': 25, 'dueDate': '2026-12-20'")), code);
        assertRefused(() -> this.service.updateSavingsAccountCharge(command("'dueDate': '2026-12-20'")), code);
        assertRefused(() -> this.service.payCharge(ID, CHARGE_ID, command("'amount': 25, 'dueDate': '2026-12-20'")), code);

        verify(this.account, never()).addCharge(any(), any(), any());
        verify(this.account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(this.mocks.get(SavingsAccountChargeRepositoryWrapper.class), never()).saveAndFlush(charge);
    }

    private static void assertRefused(final org.assertj.core.api.ThrowableAssert.ThrowingCallable call, final String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                e -> assertThat(e.getErrors()).anyMatch(error -> error.getUserMessageGlobalisationCode().contains(code)));
    }

    private SavingsAccountCharge charge() {
        final SavingsAccountCharge charge = mock(SavingsAccountCharge.class);
        when(charge.getId()).thenReturn(CHARGE_ID);
        when(charge.savingsAccount()).thenReturn(this.account);
        when(charge.getDueDate()).thenReturn(TODAY.minusDays(1));
        when(charge.amount()).thenReturn(BigDecimal.TEN);
        when(charge.amoutOutstanding()).thenReturn(BigDecimal.TEN);
        when(this.mocks.get(SavingsAccountChargeRepositoryWrapper.class).findOneWithNotFoundDetection(CHARGE_ID, ID)).thenReturn(charge);
        when(this.account.payCharge(any(), any(), any(), any(), anyBoolean(), any())).thenReturn(this.transaction);
        return charge;
    }

    @Test
    void onlyWhatDiffersOnAChargeIsChanged() {
        final SavingsAccountCharge charge = charge();
        when(charge.updateFeeOnMonthDay(any())).thenReturn(true);

        final CommandProcessingResult result = this.service.updateSavingsAccountCharge(
                command("'amount': 30, 'dueDate': '2026-12-20', 'feeOnMonthDay': '15 June', 'monthDayFormat': 'dd MMMM'"));

        verify(charge).updateAmount(new BigDecimal("30"));
        verify(charge).updateDueDate(LocalDate.of(2026, 12, 20));
        assertThat(result.getChanges()).containsKeys("amount", "dueDate", "feeOnMonthDay");
        verify(this.mocks.get(SavingsAccountChargeRepositoryWrapper.class)).saveAndFlush(charge);

        this.service.updateSavingsAccountCharge(command("'amount': 10, 'dueDate': '2026-12-14'"));
        verify(charge, times(1)).updateAmount(any());
        verify(charge, times(1)).updateDueDate(any());
    }

    @Test
    void aWaivedChargeRecalculatesInterestAndPostsItAgainForAClosedPeriod() {
        charge();

        this.service.waiveCharge(ID, CHARGE_ID);

        verify(this.account).waiveCharge(CHARGE_ID, false);
        verify(this.mocks.get(SavingsAccountInterestCalculationService.class)).calculateInterestUsing(eq(this.account), any(), eq(TODAY),
                eq(false), anyBoolean(), any(), isNull(), eq(false), eq(false));
        verifySaved();
        verifyJournalEntries();

        when(this.account.isBeforeLastPostingPeriod(any(), eq(false))).thenReturn(true);
        when(this.account.getOnHoldFunds()).thenReturn(BigDecimal.TEN);
        this.service.waiveCharge(ID, CHARGE_ID);
        verify(this.mocks.get(SavingsAccountPostInterestService.class)).postInterest(eq(this.account), any(), eq(TODAY), eq(false),
                anyBoolean(), any(), isNull(), eq(false), eq(false));
        verify(this.mocks.get(DepositAccountOnHoldTransactionRepository.class))
                .findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(this.account);
    }

    @Test
    void chargesOfAnotherBranchCannotBeWaivedOrPaid() {
        charge();
        doThrow(new NoAuthorizationException("other branch")).when(this.mocks.get(PlatformSecurityContext.class))
                .validateAccessRights(".5.");

        assertThatThrownBy(() -> this.service.waiveCharge(ID, CHARGE_ID)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.payCharge(ID, CHARGE_ID, command("'amount': 25, 'dueDate': '2026-12-20'")))
                .isInstanceOf(NoAuthorizationException.class);

        verify(this.account, never()).waiveCharge(any(), anyBoolean());
        verify(this.account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void aChargeIsRemovedFromTheAccount() {
        final SavingsAccountCharge charge = charge();

        this.service.deleteSavingsAccountCharge(ID, CHARGE_ID, command(""));

        verify(this.account).removeCharge(charge);
        verifySaved();
    }

    @Test
    void payingAChargeKeepsTheNoteAndRespectsBlocks() {
        final SavingsAccountCharge charge = charge();

        final CommandProcessingResult result = this.service.payCharge(ID, CHARGE_ID,
                command("'amount': 25, 'dueDate': '2026-12-14', 'note': 'cash'"));

        verify(this.account).validateForDebitBlock();
        verify(this.account).payCharge(eq(charge), eq(new BigDecimal("25")), eq(TODAY.minusDays(1)), any(), eq(false), isNull());
        verify(this.mocks.get(NoteRepository.class)).save(any());
        assertThat(result.getTransactionId()).isEqualTo("500");
    }

    // ---- charges paid by the jobs

    /** Each payment moves the due date on by {@code days}. */
    private SavingsAccountCharge recurring(final LocalDate firstDue, final int days) {
        final SavingsAccountCharge charge = charge();
        final LocalDate[] due = { firstDue };
        when(charge.getDueDate()).thenAnswer(call -> due[0]);
        when(charge.isNotFullyPaid()).thenReturn(true);
        doAnswer(call -> {
            due[0] = due[0].plusDays(days);
            return this.transaction;
        }).when(this.account).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        return charge;
    }

    private void verifyPaid(final SavingsAccountCharge charge, final LocalDate... dates) {
        final ArgumentCaptor<LocalDate> paid = ArgumentCaptor.forClass(LocalDate.class);
        verify(this.account, times(dates.length)).payCharge(eq(charge), eq(BigDecimal.TEN), paid.capture(), any(), eq(false), isNull());
        assertThat(paid.getAllValues()).containsExactly(dates);
    }

    @Test
    void missedAnnualFeesArePaidEachOnItsOwnDate() {
        final SavingsAccountCharge charge = recurring(LocalDate.of(2024, 12, 1), 365);

        this.service.applyAnnualFee(CHARGE_ID, ID);

        verifyPaid(charge, LocalDate.of(2024, 12, 1), LocalDate.of(2025, 12, 1), LocalDate.of(2026, 12, 1));
    }

    @Test
    void missedAnnualFeesOfALoadedAccountArePaidEachOnItsOwnDate() {
        final SavingsAccountCharge charge = recurring(LocalDate.of(2025, 12, 1), 365);

        this.service.applyAnnualFee(this.account, charge);

        verifyPaid(charge, LocalDate.of(2025, 12, 1), LocalDate.of(2026, 12, 1));
    }

    @Test
    void missedInstalmentsOfALoadedAccountArePaidToday() {
        final SavingsAccountCharge charge = recurring(LocalDate.of(2026, 12, 1), 7);

        this.service.applyChargeDue(this.account, charge);

        verifyPaid(charge, TODAY, TODAY);
    }

    @Test
    void chargesTheAccountCannotAffordAreSkipped() {
        final SavingsAccountCharge charge = recurring(LocalDate.of(2026, 12, 1), 7);
        doThrow(new InsufficientAccountBalanceException("transactionAmount", BigDecimal.ONE, null, BigDecimal.TEN)).when(this.account)
                .validateAccountBalanceDoesNotViolateOverdraft(any(), any());

        this.service.applyChargeDue(this.account, charge);
        this.service.applyAnnualFee(this.account, charge);

        verify(this.account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void aChargeWhoseDueDateDoesNotMoveOnIsPaidOnceOnly() {
        final SavingsAccountCharge charge = recurring(LocalDate.of(2026, 12, 1), 0);

        assertThatThrownBy(() -> this.service.applyChargeDue(this.account, charge)).isInstanceOf(IllegalStateException.class);

        verifyPaid(charge, TODAY);
    }

    @Test
    void aChargeOfAnotherCopyOfTheAccountIsRefused() {
        final SavingsAccountCharge charge = charge();
        final SavingsAccount copy = account(ID);

        assertThatThrownBy(() -> this.service.applyChargeDue(copy, charge)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> this.service.applyAnnualFee(copy, charge)).isInstanceOf(IllegalArgumentException.class);
    }

    // ---- ending a recurring charge

    @Test
    void onlyARecurringChargeThatIsNotDueCanBeEnded() {
        final SavingsAccountCharge charge = charge();
        assertRefused(() -> this.service.inactivateCharge(ID, CHARGE_ID), "allowed.only.for.recurring.charges");

        when(charge.isRecurringFee()).thenReturn(true);
        when(charge.isChargeIsDue(any())).thenReturn(true);
        assertRefused(() -> this.service.inactivateCharge(ID, CHARGE_ID), "not.allowed.when.charge.is.due");
        verify(this.account, never()).inactivateCharge(any(), any());

        when(charge.isChargeIsDue(any())).thenReturn(false);
        this.service.inactivateCharge(ID, CHARGE_ID);
        verify(this.account).inactivateCharge(charge, TODAY);
    }

    @Test
    void paymentsBeyondTheEndAreUndoneLatestFirst() {
        final SavingsAccountCharge charge = charge();
        when(charge.isRecurringFee()).thenReturn(true);
        when(charge.isChargeIsOverPaid(any())).thenReturn(true, false);
        when(this.account.getUpdatedChargeDetails(charge)).thenReturn(charge);
        when(this.account.allowModify()).thenReturn(true);
        final SavingsAccountTransaction later = transaction(TXN_ID + 1);
        for (final SavingsAccountTransaction payment : List.of(this.transaction, later)) {
            when(payment.isPayCharge()).thenReturn(true);
            when(payment.isNotReversed()).thenReturn(true);
            when(payment.isPaymentForCurrentCharge(charge)).thenReturn(true);
        }
        when(this.mocks.get(SavingsAccountTransactionRepository.class).findOneByIdAndSavingsAccountId(TXN_ID + 1, ID)).thenReturn(later);
        when(this.account.getTransactions()).thenReturn(List.of(later, this.transaction));

        this.service.inactivateCharge(ID, CHARGE_ID);

        verify(this.account).undoTransaction(TXN_ID + 1);
        verify(this.account, never()).undoTransaction(TXN_ID);
        verify(this.account).inactivateCharge(charge, TODAY);
    }

    // ---- the officer and withholding tax

    @Test
    void theOfficerIsChangedOnlyFromTheOneTheAccountHas() {
        final Staff from = mock(Staff.class);
        final Staff to = mock(Staff.class);
        when(to.getId()).thenReturn(12L);
        final StaffRepositoryWrapper staff = this.mocks.get(StaffRepositoryWrapper.class);
        when(staff.findByOfficeHierarchyWithNotFoundDetection(11L, ".5.")).thenReturn(from);
        when(staff.findByOfficeHierarchyWithNotFoundDetection(12L, ".5.")).thenReturn(to);
        final String fields = "'fromSavingsOfficerId': 11, 'toSavingsOfficerId': 12, 'assignmentDate': '2026-12-15'";

        assertThatThrownBy(() -> this.service.assignFieldOfficer(ID, command(fields)))
                .isInstanceOf(SavingsOfficerAssignmentException.class);
        verify(this.account, never()).reassignSavingsOfficer(any(), any());

        when(this.account.hasSavingsOfficer(from)).thenReturn(true);
        assertThat(this.service.assignFieldOfficer(ID, command(fields)).getChanges()).containsEntry("toSavingsOfficerId", 12L);
        verify(this.account).reassignSavingsOfficer(to, TODAY);
        verifySaved();
    }

    @Test
    void theOfficerIsRemovedOnlyWhenThereIsOne() {
        final String fields = "'unassignedDate': '2026-12-15'";
        assertThatThrownBy(() -> this.service.unassignFieldOfficer(ID, command(fields)))
                .isInstanceOf(SavingsOfficerUnassignmentException.class);

        when(this.account.getSavingsOfficer()).thenReturn(mock(Staff.class));
        this.service.unassignFieldOfficer(ID, command(fields));
        verify(this.account).removeSavingsOfficer(TODAY);
        verifySaved();
    }

    @Test
    void withholdingTaxNeedsATaxGroup() {
        assertThatThrownBy(() -> this.service.modifyWithHoldTax(ID, command("'withHoldTax': true")))
                .isInstanceOf(PlatformApiDataValidationException.class);

        when(this.account.getTaxGroup()).thenReturn(mock(TaxGroup.class));
        assertThat(this.service.modifyWithHoldTax(ID, command("'withHoldTax': true")).getChanges()).containsEntry("withHoldTax", true);
        verify(this.account, atLeastOnce()).setWithHoldTax(true);
    }

    // ---- dormancy

    @Test
    void theDormancyJobsMoveTheAccountOn() {
        this.service.setSubStatusInactive(ID);
        verify(this.account).setSubStatusInactive(false);
        verifyJournalEntries();

        this.service.setSubStatusDormant(ID);
        verify(this.account).setSubStatusDormant();

        this.service.escheat(ID);
        verify(this.account).escheat(any());
        verify(this.account, times(2)).updateSavingsAccountSummary(any());
        verify(this.mocks.get(SavingsAccountRepositoryWrapper.class), times(3)).saveAndFlush(this.account);
    }

    // ---- blocks and holds

    @Test
    void blocksNeedAReasonAndUnblockingClearsIt() {
        final Map<String, Object> changed = Map.of("subStatus", 400);
        when(this.account.block()).thenReturn(changed);
        when(this.account.blockCredits(any())).thenReturn(changed);
        when(this.account.blockDebits(any())).thenReturn(changed);
        when(this.account.unblock()).thenReturn(changed);
        when(this.account.unblockCredits()).thenReturn(changed);
        when(this.account.unblockDebits()).thenReturn(changed);
        final SavingsAccountRepositoryWrapper repository = this.mocks.get(SavingsAccountRepositoryWrapper.class);

        assertThatThrownBy(() -> this.service.blockAccount(ID, command(""))).isInstanceOf(PlatformDataIntegrityException.class);
        assertThatThrownBy(() -> this.service.blockCredits(ID, command(""))).isInstanceOf(PlatformDataIntegrityException.class);
        assertThatThrownBy(() -> this.service.blockDebits(ID, command("'reasonForBlock': ' '")))
                .isInstanceOf(PlatformDataIntegrityException.class);
        verify(repository, never()).save(any());

        final JsonCommand reason = command("'reasonForBlock': 'court order'");
        assertThat(this.service.blockAccount(ID, reason).getChanges()).isEqualTo(changed);
        assertThat(this.service.blockCredits(ID, reason).getChanges()).isEqualTo(changed);
        assertThat(this.service.blockDebits(ID, reason).getChanges()).isEqualTo(changed);
        verify(this.account, times(3)).updateReason("court order");

        assertThat(this.service.unblockAccount(ID).getChanges()).isEqualTo(changed);
        assertThat(this.service.unblockCredits(ID).getChanges()).isEqualTo(changed);
        assertThat(this.service.unblockDebits(ID).getChanges()).isEqualTo(changed);
        verify(this.account, times(3)).updateReason(null);
        verify(repository, times(6)).save(this.account);
    }

    @Test
    void aHoldReservesTheAmountAndAReleaseFreesIt() {
        when(this.mocks.get(SavingsAccountDomainService.class).handleHold(this.account, new BigDecimal("100"), TODAY, true))
                .thenReturn(this.transaction);

        this.service.holdAmount(ID,
                command("'transactionDate': '2026-12-15', 'transactionAmount': 100, 'lienAllowed': true, 'reasonForBlock': 'cheque'"));

        verify(this.account).holdAmount(new BigDecimal("100"));
        verify(this.transaction).updateReason("cheque");
        verify(this.transaction).setRunningBalance(argThat((Money balance) -> balance.getAmount().compareTo(new BigDecimal("900")) == 0));

        final SavingsAccountTransaction release = transaction(TXN_ID + 1);
        when(this.mocks.get(SavingsAccountTransactionDataValidator.class).validateReleaseAmountAndAssembleForm(this.transaction))
                .thenReturn(release);
        final CommandProcessingResult result = this.service.releaseAmount(ID, TXN_ID, command(""));

        verify(this.account).releaseOnHoldAmount(new BigDecimal("100"));
        verify(this.transaction).updateReleaseId(TXN_ID + 1);
        verify(this.account).addTransaction(release);
        assertThat(result.getResourceId()).isEqualTo(TXN_ID + 1);
    }

    @Test
    void aHoldThatDoesNotExistCannotBeReleased() {
        assertThatThrownBy(() -> this.service.releaseAmount(ID, 1L, command("")))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
    }

    // ---- reversals and interest

    private Long reverse(final boolean bulk, final boolean transfersAllowed) {
        return this.service.reverseTransaction(ID, TXN_ID, transfersAllowed, command("'isBulk': " + bulk)).getResourceId();
    }

    @Test
    void aReversalIsRefusedForTransfersFixedTypesAndInactiveAccounts() {
        final ClientTransactionRepository clientTransactions = this.mocks.get(ClientTransactionRepository.class);
        when(clientTransactions.existsByFundingSavingsTransactionId(TXN_ID)).thenReturn(true);
        assertThatThrownBy(() -> reverse(false, false)).isInstanceOf(PlatformServiceUnavailableException.class);

        assertThatThrownBy(() -> reverse(false, true)).isInstanceOf(PlatformServiceUnavailableException.class);

        when(this.account.allowModify()).thenReturn(true);
        when(this.account.isNotActive()).thenReturn(true);
        assertThatThrownBy(() -> reverse(false, true)).isInstanceOf(PlatformApiDataValidationException.class);

        assertThatThrownBy(() -> this.service.reverseTransaction(ID, 1L, true, command("")))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
        verifyNoInteractions(this.mocks.get(SavingsAccountDomainService.class));
    }

    @Test
    void aBulkReversalTakesEveryTransactionOfTheReference() {
        final SavingsAccountDomainService domain = this.mocks.get(SavingsAccountDomainService.class);
        final SavingsAccountTransaction other = transaction(TXN_ID + 1);
        final SavingsAccountTransaction reversal = transaction(900L);
        when(this.account.allowModify()).thenReturn(true);
        when(this.transaction.getRefNo()).thenReturn("ref-1");
        when(this.mocks.get(SavingsAccountTransactionRepository.class).findByRefNo("ref-1")).thenReturn(List.of(this.transaction, other));
        when(domain.handleReversal(this.account, List.of(this.transaction, other), false)).thenReturn(reversal);
        when(domain.handleReversal(this.account, List.of(this.transaction), false)).thenReturn(this.transaction);

        assertThat(reverse(true, false)).isEqualTo(900L);
        assertThat(reverse(false, false)).isEqualTo(TXN_ID);

        when(this.mocks.get(ClientTransactionRepository.class).existsByFundingSavingsTransactionId(TXN_ID + 1)).thenReturn(true);
        assertThatThrownBy(() -> reverse(true, false)).isInstanceOf(PlatformServiceUnavailableException.class);
    }

    @Test
    void calculatingInterestSavesTheAccountAndItsEntries() {
        this.service.calculateInterest(ID);

        verify(this.mocks.get(SavingsAccountInterestCalculationService.class)).calculateInterestUsing(eq(this.account), any(), eq(TODAY),
                eq(false), anyBoolean(), any(), isNull(), eq(false), eq(false));
        verifySaved();
        verifyJournalEntries();
    }

    @Test
    void withThePivotDateTheLoadedTransactionsAreSavedToo() {
        final SavingsAccountAssembler assembler = this.mocks.get(SavingsAccountAssembler.class);
        when(assembler.getPivotConfigStatus()).thenReturn(true);
        when(assembler.assembleFromInUserScope(ID, true)).thenReturn(this.account);
        when(this.account.getSavingsAccountTransactionsWithPivotConfig()).thenReturn(List.of(this.transaction));
        charge();

        this.service.calculateInterest(ID);
        this.service.waiveCharge(ID, CHARGE_ID);

        verify(this.mocks.get(SavingsAccountTransactionRepository.class), times(2)).saveAll(List.of(this.transaction));
        verify(this.mocks.get(SavingsAccountDomainService.class), times(2)).postJournalEntries(eq(this.account), any(), any(), eq(true));
    }

}
