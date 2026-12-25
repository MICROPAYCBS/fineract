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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderLine;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderSourceType;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownValidator;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownWritePlatformService;
import org.apache.fineract.portfolio.note.domain.Note;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.SavingsTransactionBooleanValues;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.domain.GSIMRepositoy;
import org.apache.fineract.portfolio.savings.domain.GroupSavingsIndividualMonitoring;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountCharge;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChargeRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsChannelLimitDirection;
import org.apache.fineract.portfolio.savings.domain.SavingsProduct;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPaymentChannelAllowListService;
import org.apache.fineract.portfolio.savings.service.SavingsChannelLimitCommand;
import org.apache.fineract.portfolio.savings.service.SavingsChannelLimitHold;
import org.apache.fineract.portfolio.savings.service.SavingsPaymentChannelFeeHoldService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The Micropay changes to the savings write service, found by diffing it against upstream's
 * SavingsAccountWritePlatformServiceJpaRepositoryImpl: the payment-channel allow-list and the counted denominations on
 * deposits and withdrawals, GL to savings and savings to GL, and the payment-channel fee hold on charges due.
 * Upstream's own behaviour is left to upstream's tests.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MicropaySavingsAccountWriteServiceForkChangesTest {

    private static final long SAVINGS_ID = 42L;
    private static final long GL_ID = 30L;
    private static final long TXN_ID = 500L;
    private static final LocalDate DATE = LocalDate.of(2026, 12, 15);
    private static final BigDecimal AMOUNT = new BigDecimal("250");

    // Everything the service is built from; most stay untouched here
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private org.apache.fineract.portfolio.savings.data.SavingsAccountDataValidator fromApiJsonDeserializer;
    @Mock
    private org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper;
    @Mock
    private org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper staffRepository;
    @Mock
    private SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    @Mock
    private SavingsAccountAssembler savingAccountAssembler;
    @Mock
    private org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationService savingsAccountInterestCalculationService;
    @Mock
    private SavingsAccountTransactionDataValidator savingsAccountTransactionDataValidator;
    @Mock
    private org.apache.fineract.portfolio.savings.data.SavingsAccountChargeDataValidator savingsAccountChargeDataValidator;
    @Mock
    private PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    @Mock
    private org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private SavingsAccountDomainService savingsAccountDomainService;
    @Mock
    private NoteRepository noteRepository;
    @Mock
    private org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService accountTransfersReadPlatformService;
    @Mock
    private org.apache.fineract.portfolio.client.domain.ClientTransactionRepository clientTransactionRepository;
    @Mock
    private org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService accountAssociationsReadPlatformService;
    @Mock
    private org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper chargeRepository;
    @Mock
    private SavingsAccountChargeRepositoryWrapper savingsAccountChargeRepository;
    @Mock
    private org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper holidayRepository;
    @Mock
    private org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper workingDaysRepository;
    @Mock
    private org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService configurationDomainService;
    @Mock
    private com.micropay.fineract.platform.configuration.MicropayConfigurationService micropayConfigurationService;
    @Mock
    private org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository;
    @Mock
    private org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    @Mock
    private org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper appuserRepository;
    @Mock
    private org.apache.fineract.portfolio.account.domain.StandingInstructionRepository standingInstructionRepository;
    @Mock
    private org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private GSIMRepositoy gsimRepository;
    @Mock
    private org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingService savingsAccountInterestPostingService;
    @Mock
    private org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestService savingsAccountPostInterestService;
    @Mock
    private org.apache.fineract.portfolio.savings.service.SavingsAccountActivationService savingsAccountActivationService;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private LegalTenderBreakdownValidator legalTenderBreakdownValidator;
    @Mock
    private LegalTenderBreakdownWritePlatformService legalTenderBreakdownWritePlatformService;
    @Mock
    private SavingsAccountPaymentChannelAllowListService paymentChannelAllowListService;
    @Mock
    private SavingsPaymentChannelFeeHoldService paymentChannelFeeHoldService;
    @Mock
    private org.apache.fineract.portfolio.savings.service.SavingsChannelLimitService savingsChannelLimitService;
    @Mock
    private GLAccountRepository glAccountRepository;

    @InjectMocks
    private MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl service;

    private SavingsAccount account;
    private SavingsProduct product;
    private SavingsAccountTransaction transaction;
    private final ExternalId externalId = new ExternalId("ext-1");

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("test", 6);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));

        this.product = mock(SavingsProduct.class);
        when(this.product.isCashBasedAccountingEnabled()).thenReturn(true);
        this.account = mock(SavingsAccount.class);
        when(this.account.savingsProduct()).thenReturn(this.product);
        when(this.account.getCurrency()).thenReturn(new MonetaryCurrency("UGX", 0, 0));
        when(this.account.officeId()).thenReturn(1L);
        when(this.savingAccountAssembler.assembleFrom(SAVINGS_ID, false)).thenReturn(this.account);
        when(this.savingAccountAssembler.assembleFromInUserScope(SAVINGS_ID, false)).thenReturn(this.account);
        when(this.savingAccountAssembler.assembleForTellerTransaction(SAVINGS_ID, false)).thenReturn(this.account);

        this.transaction = mock(SavingsAccountTransaction.class);
        when(this.transaction.getId()).thenReturn(TXN_ID);
        when(this.savingsAccountDomainService.handleDeposit(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean(),
                anyBoolean())).thenReturn(this.transaction);
        when(this.savingsAccountDomainService.handleWithdrawal(any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(this.transaction);
        when(this.savingsAccountDomainService.handleGlToSavings(any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(this.transaction);
        when(this.savingsAccountDomainService.handleSavingsToGl(any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(this.transaction);
        when(this.externalIdFactory.createFromCommand(any(), eq("externalId"))).thenReturn(this.externalId);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("test");
        ThreadLocalContextUtil.reset();
    }

    private static JsonCommand command(final Long glAccountId, final String note) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("yyyy-MM-dd");
        when(command.localDateValueOfParameterNamed("transactionDate")).thenReturn(DATE);
        when(command.bigDecimalValueOfParameterNamed("transactionAmount")).thenReturn(AMOUNT);
        when(command.longValueOfParameterNamed("glAccountId")).thenReturn(glAccountId);
        when(command.stringValueOfParameterNamed("note")).thenReturn(note);
        return command;
    }

    private PaymentDetail paidWith(final boolean cash) {
        final PaymentType type = mock(PaymentType.class);
        when(type.getIsCashPayment()).thenReturn(cash);
        final PaymentDetail detail = mock(PaymentDetail.class);
        when(detail.getPaymentType()).thenReturn(type);
        when(this.paymentDetailWritePlatformService.createAndPersistPaymentDetail(any(), any())).thenReturn(detail);
        return detail;
    }

    private GLAccount gl(final boolean disabled, final boolean manualEntriesAllowed) {
        final GLAccount gl = new GLAccount().setName("Suspense").setGlCode("2900").setDisabled(disabled)
                .setManualEntriesAllowed(manualEntriesAllowed);
        gl.setId(GL_ID);
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.of(gl));
        return gl;
    }

    private GroupSavingsIndividualMonitoring inGroup(final String parentDeposit) {
        final GroupSavingsIndividualMonitoring gsim = mock(GroupSavingsIndividualMonitoring.class);
        when(gsim.getId()).thenReturn(9L);
        when(gsim.getParentDeposit()).thenReturn(new BigDecimal(parentDeposit));
        when(this.account.getGsim()).thenReturn(gsim);
        when(this.gsimRepository.findById(9L)).thenReturn(Optional.of(gsim));
        return gsim;
    }

    // ---- deposit and withdrawal: allow-list and denominations

    @Test
    void depositChecksThePaymentTypeIsAllowedBeforePosting() {
        final PaymentDetail cash = paidWith(true);

        this.service.deposit(SAVINGS_ID, command(null, null));

        final InOrder order = inOrder(this.paymentChannelAllowListService, this.savingsAccountDomainService);
        order.verify(this.paymentChannelAllowListService).validatePaymentTypeAllowed(this.account, cash);
        order.verify(this.savingsAccountDomainService).handleDeposit(any(), any(), any(), any(), any(), eq(cash), eq(false), eq(true),
                eq(false));
    }

    @Test
    void paymentTypeNotAllowedStopsTheDeposit() {
        final PaymentDetail cash = paidWith(true);
        doThrow(new GeneralPlatformDomainRuleException("error.msg.payment.type.not.allowed", "not allowed"))
                .when(this.paymentChannelAllowListService).validatePaymentTypeAllowed(this.account, cash);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.deposit(SAVINGS_ID, command(null, null)));

        verifyNoInteractions(this.savingsAccountDomainService, this.legalTenderBreakdownWritePlatformService);
    }

    @Test
    void cashDepositSavesTheCountedDenominations() {
        paidWith(true);
        final JsonCommand command = command(null, null);
        final List<CashLegalTenderLine> lines = List.of(new CashLegalTenderLine());
        when(this.legalTenderBreakdownValidator.validateAndBuildLines(eq(command), eq("UGX"), eq(AMOUNT), any(),
                eq(CashLegalTenderSourceType.SAVINGS_TXN), eq(TXN_ID))).thenReturn(lines);

        this.service.deposit(SAVINGS_ID, command);

        verify(this.micropayConfigurationService).retrieveLegalTenderCaptureModeForCashTransactions();
        verify(this.legalTenderBreakdownWritePlatformService).saveLines(lines);
    }

    @Test
    void nonCashDepositSavesNoDenominations() {
        paidWith(false);

        this.service.deposit(SAVINGS_ID, command(null, null));

        verifyNoInteractions(this.legalTenderBreakdownValidator, this.legalTenderBreakdownWritePlatformService);
    }

    @Test
    void depositWithoutPaymentDetailSavesNoDenominations() {
        this.service.deposit(SAVINGS_ID, command(null, null));

        verifyNoInteractions(this.legalTenderBreakdownValidator, this.legalTenderBreakdownWritePlatformService);
    }

    @Test
    void withdrawalChecksThePaymentTypeAndSavesCashDenominations() {
        final PaymentDetail cash = paidWith(true);

        this.service.withdrawal(SAVINGS_ID, command(null, null));

        verify(this.paymentChannelAllowListService).validatePaymentTypeAllowed(this.account, cash);
        verify(this.legalTenderBreakdownWritePlatformService).saveLines(any());
    }

    @Test
    void paymentTypeNotAllowedStopsTheWithdrawal() {
        final PaymentDetail cash = paidWith(true);
        doThrow(new GeneralPlatformDomainRuleException("error.msg.payment.type.not.allowed", "not allowed"))
                .when(this.paymentChannelAllowListService).validatePaymentTypeAllowed(this.account, cash);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.withdrawal(SAVINGS_ID, command(null, null)));

        verifyNoInteractions(this.savingsAccountDomainService);
    }

    // ---- GL to savings and savings to GL

    @Test
    void glToSavingsPostsAgainstTheChosenGlAccount() {
        final GLAccount gl = gl(false, true);

        final CommandProcessingResult result = this.service.glToSavings(SAVINGS_ID, command(GL_ID, null));

        verify(this.savingsAccountTransactionDataValidator).validateGlSubstitution(any());
        verify(this.savingsAccountDomainService).handleGlToSavings(eq(this.account), any(), eq(DATE), eq(AMOUNT), isNull(), eq(gl),
                eq(false));
        verify(this.transaction).updateExternalId(this.externalId);
        verify(this.savingsAccountTransactionRepository).save(this.transaction);
        assertEquals(TXN_ID, result.getResourceId());
        assertEquals(SAVINGS_ID, result.getSavingsId());
        verifyNoInteractions(this.noteRepository);
    }

    @Test
    void savingsToGlIsARegularWithdrawalThatAppliesTheWithdrawalFee() {
        final GLAccount gl = gl(false, true);

        this.service.savingsToGl(SAVINGS_ID, command(GL_ID, null));

        final ArgumentCaptor<SavingsTransactionBooleanValues> flags = ArgumentCaptor.forClass(SavingsTransactionBooleanValues.class);
        verify(this.savingsAccountDomainService).handleSavingsToGl(eq(this.account), any(), eq(DATE), eq(AMOUNT), isNull(), flags.capture(),
                eq(gl), eq(false));
        assertEquals(false, flags.getValue().isAccountTransfer());
        assertEquals(true, flags.getValue().isRegularTransaction());
        assertEquals(true, flags.getValue().isApplyWithdrawFee());
        assertEquals(false, flags.getValue().isForceWithdrawal());
    }

    @Test
    void glSubstitutionWorksWithAccrualAccountingAlone() {
        when(this.product.isCashBasedAccountingEnabled()).thenReturn(false);
        when(this.product.isAccrualBasedAccountingEnabled()).thenReturn(true);
        gl(false, true);

        this.service.glToSavings(SAVINGS_ID, command(GL_ID, null));

        verify(this.savingsAccountDomainService).handleGlToSavings(any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void glSubstitutionNeedsAccountingOnTheProduct() {
        when(this.product.isCashBasedAccountingEnabled()).thenReturn(false);
        when(this.product.isAccrualBasedAccountingEnabled()).thenReturn(false);

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.glToSavings(SAVINGS_ID, command(GL_ID, null)));

        assertEquals("error.msg.savingsaccount.transaction.accounting.not.enabled", ex.getGlobalisationMessageCode());
        verifyNoInteractions(this.savingsAccountDomainService, this.glAccountRepository);
    }

    @Test
    void glSubstitutionToAnUnknownGlAccountFails() {
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.empty());

        assertThrows(GLAccountNotFoundException.class, () -> this.service.savingsToGl(SAVINGS_ID, command(GL_ID, null)));

        verifyNoInteractions(this.savingsAccountDomainService);
    }

    @Test
    void glSubstitutionToADisabledGlAccountFails() {
        gl(true, true);

        assertThrows(JournalEntryInvalidException.class, () -> this.service.glToSavings(SAVINGS_ID, command(GL_ID, null)));

        verifyNoInteractions(this.savingsAccountDomainService);
    }

    @Test
    void glSubstitutionToAGlAccountWithoutManualEntriesFails() {
        gl(false, false);

        assertThrows(JournalEntryInvalidException.class, () -> this.service.savingsToGl(SAVINGS_ID, command(GL_ID, null)));

        verifyNoInteractions(this.savingsAccountDomainService);
    }

    @Test
    void glSubstitutionChecksThePaymentTypeIsAllowed() {
        final PaymentDetail detail = paidWith(false);
        gl(false, true);
        doThrow(new GeneralPlatformDomainRuleException("error.msg.payment.type.not.allowed", "not allowed"))
                .when(this.paymentChannelAllowListService).validatePaymentTypeAllowed(this.account, detail);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.glToSavings(SAVINGS_ID, command(GL_ID, null)));

        verifyNoInteractions(this.savingsAccountDomainService);
    }

    @Test
    void glToSavingsAddsToTheGroupParentDeposit() {
        gl(false, true);
        final GroupSavingsIndividualMonitoring gsim = inGroup("1000");

        this.service.glToSavings(SAVINGS_ID, command(GL_ID, null));

        verify(gsim).setParentDeposit(new BigDecimal("1250"));
        verify(this.gsimRepository).save(gsim);
    }

    @Test
    void savingsToGlTakesFromTheGroupParentDeposit() {
        gl(false, true);
        final GroupSavingsIndividualMonitoring gsim = inGroup("1000");

        this.service.savingsToGl(SAVINGS_ID, command(GL_ID, null));

        verify(gsim).setParentDeposit(new BigDecimal("750"));
    }

    @Test
    void glSubstitutionKeepsTheNote() {
        gl(false, true);

        this.service.savingsToGl(SAVINGS_ID, command(GL_ID, "Suspense clearance"));

        verify(this.noteRepository).save(any(Note.class));
    }

    @Test
    void glSubstitutionWithABlankNoteSavesNoNote() {
        gl(false, true);

        this.service.glToSavings(SAVINGS_ID, command(GL_ID, "   "));

        verifyNoInteractions(this.noteRepository);
    }

    @Test
    void cashGlSubstitutionSavesTheCountedDenominations() {
        paidWith(true);
        gl(false, true);

        this.service.glToSavings(SAVINGS_ID, command(GL_ID, null));

        verify(this.legalTenderBreakdownWritePlatformService).saveLines(any());
    }

    // ---- charges due and the payment-channel fee hold

    private SavingsAccountCharge dueCharge() {
        final SavingsAccountCharge charge = mock(SavingsAccountCharge.class);
        when(charge.isNotFullyPaid()).thenReturn(true);
        when(charge.getDueDate()).thenReturn(DATE.minusDays(1));
        when(this.savingsAccountChargeRepository.findOneWithNotFoundDetection(7L, SAVINGS_ID)).thenReturn(charge);
        return charge;
    }

    @Test
    void chargeWhoseCollectionIsPausedIsNotPaid() {
        final SavingsAccountCharge charge = dueCharge();
        when(this.paymentChannelFeeHoldService.isCollectionPaused(charge)).thenReturn(true);

        assertNull(this.service.applyChargeDue(7L, SAVINGS_ID));

        verify(this.paymentChannelFeeHoldService, never()).advancePastClosedHolds(any());
        verify(charge, never()).savingsAccount();
        verifyNoInteractions(this.savingsAccountTransactionRepository);
    }

    @Test
    void instalmentInAClosedHoldIsSkippedNotPaid() {
        final SavingsAccountCharge charge = dueCharge();
        when(this.paymentChannelFeeHoldService.advancePastClosedHolds(charge)).thenReturn(true);

        // still due, so the job calls again for the next instalment
        assertEquals(DATE.minusDays(1), this.service.applyChargeDue(7L, SAVINGS_ID));

        verify(charge, never()).savingsAccount();
        verifyNoInteractions(this.savingsAccountTransactionRepository);
    }

    @Test
    void chargeNotYetDueIsNotPaidAndNotHoldChecked() {
        final SavingsAccountCharge charge = dueCharge();
        when(charge.getDueDate()).thenReturn(DATE);

        assertNull(this.service.applyChargeDue(7L, SAVINGS_ID));

        verify(this.paymentChannelFeeHoldService, never()).advancePastClosedHolds(any());
    }

    // ---- undo and adjust: channel limits and GL substitution

    private static final long OLD_TXN_ID = 400L;
    private static final long NEW_TXN_ID = 600L;

    /** The transaction being undone or adjusted, on an active account that allows changes. */
    private SavingsAccountTransaction existing(final SavingsAccountTransactionType type) {
        when(this.account.getId()).thenReturn(SAVINGS_ID);
        when(this.account.allowModify()).thenReturn(true);
        when(this.account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(this.account.getTransactions()).thenReturn(List.of());
        final SavingsAccountTransaction existing = mock(SavingsAccountTransaction.class);
        when(existing.getId()).thenReturn(OLD_TXN_ID);
        when(existing.getSavingsAccount()).thenReturn(this.account);
        when(existing.getTransactionType()).thenReturn(type);
        when(existing.getTransactionDate()).thenReturn(DATE.minusDays(3));
        final boolean deposit = type == SavingsAccountTransactionType.DEPOSIT || type == SavingsAccountTransactionType.GL_TO_SAVINGS;
        when(existing.isDeposit()).thenReturn(deposit);
        when(existing.isWithdrawal()).thenReturn(!deposit);
        when(existing.isGlToSavings()).thenReturn(type == SavingsAccountTransactionType.GL_TO_SAVINGS);
        when(existing.isSavingsToGl()).thenReturn(type == SavingsAccountTransactionType.SAVINGS_TO_GL);
        when(this.savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(OLD_TXN_ID, SAVINGS_ID)).thenReturn(existing);
        return existing;
    }

    /** The replacement an adjustment creates; it gets its id when saved. */
    private SavingsAccountTransaction replacement() {
        final SavingsAccountTransaction replacement = mock(SavingsAccountTransaction.class);
        when(replacement.getId()).thenReturn(NEW_TXN_ID);
        when(this.account.deposit(any(), any(), anyBoolean(), any(), anyString())).thenReturn(replacement);
        when(this.account.withdraw(any(), anyBoolean(), anyBoolean(), any(), anyString(), any())).thenReturn(replacement);
        return replacement;
    }

    private SavingsChannelLimitHold limitHold() {
        final SavingsChannelLimitHold hold = new SavingsChannelLimitHold(AMOUNT, List.of());
        when(this.savingsChannelLimitService.authorize(any())).thenReturn(hold);
        return hold;
    }

    private SavingsAccountTransaction feeSharing(final String refNo, final long id, final SavingsAccount owner) {
        final SavingsAccountTransaction fee = mock(SavingsAccountTransaction.class);
        when(fee.getId()).thenReturn(id);
        when(fee.getSavingsAccount()).thenReturn(owner);
        when(fee.isWithdrawalFeeAndNotReversed()).thenReturn(true);
        return fee;
    }

    @Test
    void undoReleasesTheChannelLimitBeforeUndoing() {
        existing(SavingsAccountTransactionType.DEPOSIT);

        this.service.undoTransaction(SAVINGS_ID, OLD_TXN_ID, false);

        final InOrder order = inOrder(this.savingsChannelLimitService, this.account);
        order.verify(this.savingsChannelLimitService).release(OLD_TXN_ID);
        order.verify(this.account).undoTransaction(OLD_TXN_ID);
    }

    @Test
    void undoOfAnInactiveAccountReleasesNothing() {
        existing(SavingsAccountTransactionType.DEPOSIT);
        when(this.account.isNotActive()).thenReturn(true);

        assertThrows(RuntimeException.class, () -> this.service.undoTransaction(SAVINGS_ID, OLD_TXN_ID, false));

        verifyNoInteractions(this.savingsChannelLimitService);
    }

    @Test
    void undoingAWithdrawalAlsoReleasesItsFee() {
        final SavingsAccountTransaction withdrawal = existing(SavingsAccountTransactionType.WITHDRAWAL);
        when(withdrawal.getRefNo()).thenReturn("ref-1");
        final SavingsAccountTransaction fee = feeSharing("ref-1", 401L, this.account);
        when(this.savingsAccountTransactionRepository.findByRefNo("ref-1")).thenReturn(List.of(withdrawal, fee));

        this.service.undoTransaction(SAVINGS_ID, OLD_TXN_ID, false);

        verify(this.savingsChannelLimitService).release(401L);
        verify(this.account).undoTransaction(401L);
    }

    @Test
    void feeOfAnotherAccountWithTheSameReferenceIsLeftAlone() {
        final SavingsAccountTransaction withdrawal = existing(SavingsAccountTransactionType.WITHDRAWAL);
        when(withdrawal.getRefNo()).thenReturn("ref-1");
        final SavingsAccount other = mock(SavingsAccount.class);
        when(other.getId()).thenReturn(SAVINGS_ID + 1);
        final SavingsAccountTransaction fee = feeSharing("ref-1", 401L, other);
        when(this.savingsAccountTransactionRepository.findByRefNo("ref-1")).thenReturn(List.of(fee));

        this.service.undoTransaction(SAVINGS_ID, OLD_TXN_ID, false);

        verify(this.savingsChannelLimitService, never()).release(401L);
        verify(this.account, never()).undoTransaction(401L);
    }

    @Test
    void undoingAnOldWithdrawalWithoutReferenceReleasesTheFeeAfterIt() {
        existing(SavingsAccountTransactionType.WITHDRAWAL);
        final SavingsAccountTransaction fee = feeSharing(null, OLD_TXN_ID + 1, this.account);
        when(this.savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(OLD_TXN_ID + 1, SAVINGS_ID)).thenReturn(fee);

        this.service.undoTransaction(SAVINGS_ID, OLD_TXN_ID, false);

        verify(this.savingsChannelLimitService).release(OLD_TXN_ID + 1);
        verify(this.account).undoTransaction(OLD_TXN_ID + 1);
    }

    @Test
    void adjustingADepositMovesTheChannelLimitToTheReplacement() {
        existing(SavingsAccountTransactionType.DEPOSIT);
        replacement();
        final SavingsChannelLimitHold hold = limitHold();
        final PaymentDetail detail = paidWith(false);

        final CommandProcessingResult result = this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(null, null));

        final ArgumentCaptor<SavingsChannelLimitCommand> limit = ArgumentCaptor.forClass(SavingsChannelLimitCommand.class);
        final InOrder order = inOrder(this.savingsChannelLimitService, this.account);
        order.verify(this.savingsChannelLimitService).release(OLD_TXN_ID);
        order.verify(this.savingsChannelLimitService).authorize(limit.capture());
        order.verify(this.account).undoTransaction(OLD_TXN_ID);
        order.verify(this.savingsChannelLimitService).record(hold, NEW_TXN_ID);
        assertEquals(SavingsChannelLimitDirection.CREDIT, limit.getValue().direction());
        assertEquals(AMOUNT, limit.getValue().amount());
        assertEquals(DATE, limit.getValue().transactionDate());
        assertEquals(detail, limit.getValue().paymentDetail());
        assertEquals(true, limit.getValue().regularTransaction());
        assertEquals(NEW_TXN_ID, result.getResourceId());
        verify(this.savingsAccountTransactionDataValidator).validate(any());
        verify(this.savingsAccountTransactionDataValidator, never()).validateGlSubstitutionAdjustment(any());
    }

    @Test
    void adjustingAWithdrawalAuthorizesADebitOfTheSameType() {
        existing(SavingsAccountTransactionType.WITHDRAWAL);
        replacement();
        limitHold();

        this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(null, null));

        final ArgumentCaptor<SavingsChannelLimitCommand> limit = ArgumentCaptor.forClass(SavingsChannelLimitCommand.class);
        verify(this.savingsChannelLimitService).authorize(limit.capture());
        assertEquals(SavingsChannelLimitDirection.DEBIT, limit.getValue().direction());
        verify(this.account).withdraw(any(), eq(true), eq(false), any(), anyString(), eq(SavingsAccountTransactionType.WITHDRAWAL));
    }

    @Test
    void channelLimitRefusalStopsTheAdjustment() {
        existing(SavingsAccountTransactionType.DEPOSIT);
        when(this.savingsChannelLimitService.authorize(any()))
                .thenThrow(new GeneralPlatformDomainRuleException("error.msg.limit", "over the limit"));

        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(null, null)));

        verify(this.account, never()).undoTransaction(anyLong());
        verify(this.savingsChannelLimitService, never()).record(any(), any());
        verify(this.savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void adjustingGlToSavingsKeepsItsTypeAndGlAccount() {
        final SavingsAccountTransaction original = existing(SavingsAccountTransactionType.GL_TO_SAVINGS);
        when(original.getGlAccountId()).thenReturn(GL_ID);
        final SavingsAccountTransaction replacement = replacement();
        limitHold();
        final GLAccount gl = gl(false, true);

        this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(null, null));

        verify(this.savingsAccountTransactionDataValidator).validateGlSubstitutionAdjustment(any());
        verify(this.savingsAccountTransactionDataValidator, never()).validate(any());
        verify(this.account).deposit(any(), eq(SavingsAccountTransactionType.GL_TO_SAVINGS), eq(false), any(), anyString());
        verify(replacement).setGlAccount(gl);
    }

    @Test
    void adjustingSavingsToGlCanMoveItToAnotherGlAccount() {
        final SavingsAccountTransaction original = existing(SavingsAccountTransactionType.SAVINGS_TO_GL);
        when(original.getGlAccountId()).thenReturn(GL_ID + 1);
        final SavingsAccountTransaction replacement = replacement();
        limitHold();
        final GLAccount gl = gl(false, true);

        this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(GL_ID, null));

        verify(this.account).withdraw(any(), eq(true), eq(false), any(), anyString(), eq(SavingsAccountTransactionType.SAVINGS_TO_GL));
        verify(replacement).setGlAccount(gl);
        verify(this.glAccountRepository, never()).findById(GL_ID + 1);
    }

    @Test
    void adjustingAGlTransactionOntoADisabledGlAccountFails() {
        existing(SavingsAccountTransactionType.GL_TO_SAVINGS);
        replacement();
        limitHold();
        gl(true, true);

        assertThrows(JournalEntryInvalidException.class,
                () -> this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(GL_ID, null)));

        verify(this.savingsChannelLimitService, never()).record(any(), any());
        verify(this.savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void plainDepositAdjustmentSetsNoGlAccount() {
        existing(SavingsAccountTransactionType.DEPOSIT);
        final SavingsAccountTransaction replacement = replacement();
        limitHold();

        this.service.adjustSavingsTransaction(SAVINGS_ID, OLD_TXN_ID, command(GL_ID, null));

        verify(replacement, never()).setGlAccount(any());
        verifyNoInteractions(this.glAccountRepository);
    }
}
