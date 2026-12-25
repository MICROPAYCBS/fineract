/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.cashvariance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.service.TillPostingDates;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.domain.CashierRepository;
import org.apache.fineract.organisation.teller.domain.CashierTransaction;
import org.apache.fineract.organisation.teller.domain.CashierTransactionRepository;
import org.apache.fineract.organisation.teller.domain.CashierTxnType;
import org.apache.fineract.organisation.teller.domain.Teller;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.serialization.TellerCommandFromApiJsonDeserializer;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownValidator;
import org.apache.fineract.organisation.teller.service.TellerManagementReadPlatformService;
import org.apache.fineract.organisation.teller.service.TellerWritePlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Close of day and the resolution of a shortage or overage. The ledger side is checked through the journal entries the
 * service saves; the SQL is mocked.
 */
@ExtendWith(MockitoExtension.class)
class CashVarianceServiceTest {

    private static final long CASHIER_ID = 3L;
    private static final long VARIANCE_ID = 11L;
    private static final long USER_ID = 7L;
    private static final long MAKER_ID = 8L;
    private static final long OFFICE_ID = 1L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CashierRepository cashierRepository;
    @Mock
    private CashierTransactionRepository cashierTxnRepository;
    @Mock
    private JournalEntryRepository journalEntryRepository;
    @Mock
    private FinancialActivityAccountRepository financialActivityAccounts;
    @Mock
    private GLAccountRepositoryWrapper glAccounts;
    @Mock
    private TellerManagementReadPlatformService tellerReadService;
    @Mock
    private TellerWritePlatformService tellerWriteService;
    @Mock
    private TellerCommandFromApiJsonDeserializer tellerDeserializer;
    @Mock
    private LegalTenderBreakdownValidator legalTenderValidator;
    @Mock
    private TillPostingDates postingDates;

    private CashVarianceService service;
    private AppUser user;
    private Office office;
    private Cashier cashier;
    private GLAccount tellerCash;
    private GLAccount mainVault;
    private GLAccount shortages;
    private GLAccount overages;
    private GLAccount chosen;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        this.service = new CashVarianceService(this.jdbc, this.context, new FromJsonHelper(), this.cashierRepository,
                this.cashierTxnRepository, this.journalEntryRepository, this.financialActivityAccounts, this.glAccounts,
                this.tellerReadService, this.tellerWriteService, this.tellerDeserializer, this.legalTenderValidator, this.postingDates);

        this.office = mock(Office.class);
        lenient().when(this.office.getId()).thenReturn(OFFICE_ID);
        lenient().when(this.office.getHierarchy()).thenReturn(".");
        this.user = mock(AppUser.class);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.user.getOffice()).thenReturn(this.office);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);

        final Teller teller = mock(Teller.class);
        lenient().when(teller.getId()).thenReturn(2L);
        lenient().when(teller.getOffice()).thenReturn(this.office);
        final Staff staff = mock(Staff.class);
        lenient().when(staff.getId()).thenReturn(5L);
        this.cashier = mock(Cashier.class);
        lenient().when(this.cashier.getTeller()).thenReturn(teller);
        lenient().when(this.cashier.getStaff()).thenReturn(staff);
        lenient().when(this.cashierRepository.findById(CASHIER_ID)).thenReturn(Optional.of(this.cashier));

        this.tellerCash = mapped(FinancialActivity.CASH_AT_TELLER, 20L);
        this.mainVault = mapped(FinancialActivity.CASH_AT_MAINVAULT, 21L);
        this.shortages = mapped(FinancialActivity.CASHIER_SHORTAGES, 22L);
        this.overages = mapped(FinancialActivity.CASHIER_OVERAGES, 23L);
        this.chosen = gl(30L);
        lenient().when(this.glAccounts.findOneWithNotFoundDetection(30L)).thenReturn(this.chosen);

        lenient().when(this.jdbc.queryForObject(startsWith("SELECT MAX(id) FROM m_cashier_cash_variance"), eq(Long.class), eq(CASHIER_ID)))
                .thenReturn(VARIANCE_ID);
        lenient().when(this.tellerWriteService.settleCashFromCashier(eq(CASHIER_ID), any(JsonCommand.class)))
                .thenReturn(new CommandProcessingResultBuilder().withSubEntityId(99L).build());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static GLAccount gl(final long id) {
        final GLAccount account = new GLAccount();
        account.setId(id);
        return account;
    }

    private GLAccount mapped(final FinancialActivity activity, final long id) {
        final GLAccount account = gl(id);
        final FinancialActivityAccount mapping = mock(FinancialActivityAccount.class);
        lenient().when(mapping.getGlAccount()).thenReturn(account);
        lenient().when(this.financialActivityAccounts.findByFinancialActivityType(activity.getValue())).thenReturn(mapping);
        return account;
    }

    private static JsonCommand command(final String json, final Long commandId) {
        final JsonCommand command = mock(JsonCommand.class);
        lenient().when(command.json()).thenReturn(json);
        lenient().when(command.commandId()).thenReturn(commandId);
        return command;
    }

    private static String count(final String counted, final String note, final String expectedAmount) {
        return "{\"currencyCode\": \"UGX\", \"txnAmount\": \"" + counted + "\", \"txnDate\": \"2026-12-15\""
                + (note == null ? "" : ", \"txnNote\": \"" + note + "\"")
                + (expectedAmount == null ? "" : ", \"expectedAmount\": " + expectedAmount)
                + ", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}";
    }

    private void tillHolds(final String amount) {
        when(this.tellerReadService.retrieveCashierNetCash(CASHIER_ID, "UGX")).thenReturn(new BigDecimal(amount));
    }

    private record Line(Long glAccountId, String side, BigDecimal amount) {

        static Line of(final GLAccount account, final JournalEntryType side, final String amount) {
            return new Line(account.getId(), side.name(), new BigDecimal(amount));
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof Line that && this.glAccountId.equals(that.glAccountId) && this.side.equals(that.side)
                    && this.amount.compareTo(that.amount) == 0;
        }

        @Override
        public int hashCode() {
            return this.glAccountId.hashCode() * 31 + this.side.hashCode();
        }
    }

    private List<Line> journal() {
        final ArgumentCaptor<JournalEntry> entries = ArgumentCaptor.forClass(JournalEntry.class);
        verify(this.journalEntryRepository, org.mockito.Mockito.atLeast(0)).saveAndFlush(entries.capture());
        return entries.getAllValues().stream().map(e -> new Line(e.getGlAccount().getId(),
                e.isDebitEntry() ? JournalEntryType.DEBIT.name() : JournalEntryType.CREDIT.name(), e.getAmount())).toList();
    }

    private CashierTransaction varianceTxn() {
        final ArgumentCaptor<CashierTransaction> txn = ArgumentCaptor.forClass(CashierTransaction.class);
        verify(this.cashierTxnRepository).saveAndFlush(txn.capture());
        return txn.getValue();
    }

    private List<Object> insertArgs(final String table) {
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbc).update(startsWith("INSERT INTO " + table + " "), args.capture());
        return java.util.Arrays.asList(args.getValue());
    }

    private static String code(final GeneralPlatformDomainRuleException ex) {
        return ex.getGlobalisationMessageCode();
    }

    private static Set<String> failedParameters(final PlatformApiDataValidationException ex) {
        return ex.getErrors().stream().map(ApiParameterError::getParameterName).collect(Collectors.toSet());
    }

    // ---- close

    @Test
    void countEqualToTheTillIsAnOrdinarySettlement() {
        tillHolds("1000");

        final CommandProcessingResult result = this.service.close(CASHIER_ID, command(count("1000", null, null), null));

        assertEquals("SETTLED", result.getChanges().get("status"));
        assertEquals(99L, result.getChanges().get("settleTransactionId"));
        verify(this.tellerWriteService).settleCashFromCashier(eq(CASHIER_ID), any(JsonCommand.class));
        verify(this.jdbc, never()).update(startsWith("INSERT"), any(Object[].class));
        verify(this.journalEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void emptyTillAndNothingCountedIsRefused() {
        tillHolds("0");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.close(CASHIER_ID, command(count("0", null, null), null)));

        assertEquals("error.msg.cash.variance.nothing.to.close", code(ex));
        verify(this.tellerWriteService, never()).settleCashFromCashier(any(), any());
    }

    @Test
    void tillThatMovedSinceTheCountIsRefused() {
        tillHolds("1000");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.close(CASHIER_ID, command(count("900", "Short", "950"), null)));

        assertEquals("error.msg.cash.variance.till.changed", code(ex));
        verify(this.tellerWriteService, never()).settleCashFromCashier(any(), any());
    }

    @Test
    void expectedAmountIsNotPassedOnToTheSettlement() {
        tillHolds("1000");

        this.service.close(CASHIER_ID, command(count("1000", null, "1000"), null));

        final ArgumentCaptor<String> settleJson = ArgumentCaptor.forClass(String.class);
        verify(this.tellerDeserializer).validateForCashTxnForCashier(settleJson.capture());
        assertEquals(false, settleJson.getValue().contains("expectedAmount"), settleJson.getValue());
    }

    @Test
    void shortageSettlesTheCountAndPostsTheDifferenceToShortages() {
        tillHolds("1000");

        final CommandProcessingResult result = this.service.close(CASHIER_ID, command(count("900", "Short at close", "1000"), null));

        assertEquals(CashVarianceConstants.STATUS_APPROVED, result.getChanges().get("status"));
        assertEquals(CashVarianceConstants.TYPE_SHORTAGE, result.getChanges().get("varianceType"));
        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) result.getChanges().get("varianceAmount")));
        assertEquals(VARIANCE_ID, result.getSubResourceId());
        assertEquals(CASHIER_ID, result.getResourceId());
        verify(this.tellerWriteService).settleCashFromCashier(eq(CASHIER_ID), any(JsonCommand.class));

        final CashierTransaction txn = varianceTxn();
        assertEquals(CashierTxnType.SHORTAGE.getId(), txn.getTxnType());
        assertEquals(0, new BigDecimal("100").compareTo(txn.getTxnAmount()));
        assertEquals("cashvariance", txn.getEntityType());
        assertEquals(VARIANCE_ID, txn.getEntityId());

        assertEquals(
                List.of(Line.of(this.shortages, JournalEntryType.DEBIT, "100"), Line.of(this.tellerCash, JournalEntryType.CREDIT, "100")),
                journal());

        final List<Object> insert = insertArgs("m_cashier_cash_variance");
        assertEquals(CashVarianceConstants.TYPE_SHORTAGE, insert.get(10));
        assertEquals(USER_ID, insert.get(14)); // declared by the user who ran it
        assertEquals(null, insert.get(16)); // no checker
    }

    @Test
    void shortageWithNothingCountedPostsTheWholeTillWithoutASettlement() {
        tillHolds("250");

        this.service.close(CASHIER_ID, command(count("0", "Till empty", null), null));

        verify(this.tellerWriteService, never()).settleCashFromCashier(any(), any());
        verify(this.legalTenderValidator, never()).validateAndBuildLinesRequired(any(), anyString(), any(), any(), any());
        assertEquals(
                List.of(Line.of(this.shortages, JournalEntryType.DEBIT, "250"), Line.of(this.tellerCash, JournalEntryType.CREDIT, "250")),
                journal());
    }

    @Test
    void overageGoesOnTheTillBeforeTheWholeCountIsSettled() {
        tillHolds("1000");

        final CommandProcessingResult result = this.service.close(CASHIER_ID, command(count("1100", "Over at close", null), null));

        assertEquals(CashVarianceConstants.TYPE_OVERAGE, result.getChanges().get("varianceType"));
        final InOrder order = inOrder(this.cashierTxnRepository, this.tellerWriteService);
        order.verify(this.cashierTxnRepository).saveAndFlush(any(CashierTransaction.class));
        order.verify(this.tellerWriteService).settleCashFromCashier(eq(CASHIER_ID), any(JsonCommand.class));
        assertEquals(CashierTxnType.OVERAGE.getId(), varianceTxn().getTxnType());
        assertEquals(
                List.of(Line.of(this.tellerCash, JournalEntryType.DEBIT, "100"), Line.of(this.overages, JournalEntryType.CREDIT, "100")),
                journal());
    }

    @Test
    void varianceNeedsAReason() {
        tillHolds("1000");

        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.close(CASHIER_ID, command(count("900", null, null), null)));

        assertEquals(Set.of("txnNote"), failedParameters(ex));
        verify(this.tellerWriteService, never()).settleCashFromCashier(any(), any());
        verify(this.journalEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void negativeCountIsRefused() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.close(CASHIER_ID, command(count("-1", "x", null), null)));

        assertEquals(Set.of("txnAmount"), failedParameters(ex));
    }

    @Test
    void countedDenominationsAreCheckedWhenCashWasCounted() {
        tillHolds("1000");

        this.service.close(CASHIER_ID, command(count("1000", null, null), null));

        verify(this.legalTenderValidator).validateAndBuildLinesRequired(any(), eq("UGX"), any(), any(), any());
    }

    @Test
    void shortageNeedsTheShortagesAccountMapped() {
        tillHolds("1000");
        when(this.financialActivityAccounts.findByFinancialActivityType(FinancialActivity.CASHIER_SHORTAGES.getValue())).thenReturn(null);

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.close(CASHIER_ID, command(count("900", "Short", null), null)));

        assertEquals("error.msg.cash.variance.account.not.mapped", code(ex));
        verify(this.tellerWriteService, never()).settleCashFromCashier(any(), any());
    }

    @Test
    void cashierInAnotherBranchIsOutOfScope() {
        final Office mine = mock(Office.class);
        when(mine.getHierarchy()).thenReturn(".1.");
        when(this.user.getOffice()).thenReturn(mine);
        when(this.office.getHierarchy()).thenReturn(".2.");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.close(CASHIER_ID, command(count("900", "Short", null), null)));

        assertEquals("error.msg.cash.variance.office.out.of.scope", code(ex));
    }

    @Test
    void unknownCashierIsNotFound() {
        assertThrows(CashierNotFoundException.class, () -> this.service.close(404L, command(count("900", "Short", null), null)));
    }

    @Test
    void underMakerCheckerTheMakerDeclaresAndTheCheckerDecides() {
        tillHolds("1000");
        lenient().when(this.jdbc.queryForList(startsWith("SELECT maker_id"), eq(Long.class), eq(50L))).thenReturn(List.of(MAKER_ID));

        this.service.close(CASHIER_ID, command(count("900", "Short", null), 50L));

        final List<Object> insert = insertArgs("m_cashier_cash_variance");
        assertEquals(MAKER_ID, insert.get(14)); // declared_by
        assertEquals(USER_ID, insert.get(16)); // decided_by
    }

    @Test
    void closeWorksForLargeUserAndOfficeIds() {
        // The id used to be the time, user id and office id joined and read as a long: 20 digits here, which overflowed
        tillHolds("1000");
        when(this.user.getId()).thenReturn(1000L);
        when(this.office.getId()).thenReturn(100L);

        this.service.close(CASHIER_ID, command(count("900", "Short at close", null), null));

        final ArgumentCaptor<JournalEntry> entries = ArgumentCaptor.forClass(JournalEntry.class);
        verify(this.journalEntryRepository, org.mockito.Mockito.times(2)).saveAndFlush(entries.capture());
        final String id = entries.getAllValues().get(0).getTransactionId();
        assertEquals(id, entries.getAllValues().get(1).getTransactionId(), "both sides of the entry share one transaction id");
        assertTrue(id.startsWith("CV-"), id);
        assertTrue(id.length() <= 50, id);
    }

    // ---- resolve

    private void varianceRow(final String type, final String status, final String outstanding) {
        final Map<String, Object> row = new HashMap<>();
        row.put("CASHIER_ID", CASHIER_ID);
        row.put("VARIANCE_TYPE", type);
        row.put("STATUS", status);
        row.put("OUTSTANDING_AMOUNT", new BigDecimal(outstanding));
        row.put("CURRENCY_CODE", "UGX");
        when(this.jdbc.queryForList(startsWith("SELECT * FROM m_cashier_cash_variance"), eq(VARIANCE_ID)))
                .thenReturn(new ArrayList<>(List.of(row)));
    }

    private static String resolution(final String amount, final Long glAccountId, final String note) {
        return "{\"amount\": \"" + amount + "\", \"txnDate\": \"2026-12-16\""
                + (glAccountId == null ? "" : ", \"glAccountId\": " + glAccountId) + (note == null ? "" : ", \"note\": \"" + note + "\"")
                + ", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}";
    }

    private Object[] statusUpdate() {
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbc).update(startsWith("UPDATE m_cashier_cash_variance SET outstanding_amount"), args.capture());
        return args.getValue();
    }

    @Test
    void partRecoveryIntoTheVaultLeavesTheRestOutstanding() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        final CommandProcessingResult result = this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER,
                command(resolution("40", null, null), null));

        assertEquals(CashVarianceConstants.STATUS_APPROVED, result.getChanges().get("status"));
        assertEquals(0, new BigDecimal("60").compareTo((BigDecimal) result.getChanges().get("outstandingAmount")));
        assertEquals(List.of(Line.of(this.mainVault, JournalEntryType.DEBIT, "40"), Line.of(this.shortages, JournalEntryType.CREDIT, "40")),
                journal());
        final Object[] update = statusUpdate();
        assertEquals(0, new BigDecimal("60").compareTo((BigDecimal) update[0]));
        assertEquals(CashVarianceConstants.STATUS_APPROVED, update[1]);
    }

    @Test
    void fullRecoveryClearsTheShortage() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        final CommandProcessingResult result = this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER,
                command(resolution("100", null, "Paid back"), null));

        assertEquals(CashVarianceConstants.STATUS_CLEARED, result.getChanges().get("status"));
        assertEquals(CashVarianceConstants.STATUS_CLEARED, statusUpdate()[1]);
    }

    @Test
    void writeOffDebitsTheChosenAccount() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        this.service.resolve(VARIANCE_ID, CashVarianceConstants.WRITEOFF, command(resolution("100", 30L, "Approved loss"), null));

        assertEquals(List.of(Line.of(this.chosen, JournalEntryType.DEBIT, "100"), Line.of(this.shortages, JournalEntryType.CREDIT, "100")),
                journal());
    }

    @Test
    void writeOffNeedsAnAccountAndANote() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.WRITEOFF, command(resolution("10", null, null), null)));

        assertEquals(Set.of("glAccountId", "note"), failedParameters(ex));
    }

    @Test
    void clearingAnOverageCreditsTheChosenAccount() {
        varianceRow(CashVarianceConstants.TYPE_OVERAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        this.service.resolve(VARIANCE_ID, CashVarianceConstants.CLEAR, command(resolution("100", 30L, "Owner found"), null));

        assertEquals(List.of(Line.of(this.overages, JournalEntryType.DEBIT, "100"), Line.of(this.chosen, JournalEntryType.CREDIT, "100")),
                journal());
    }

    @Test
    void shortageCannotBeCleared() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.CLEAR, command(resolution("10", 30L, "x"), null)));

        assertEquals("error.msg.cash.variance.wrong.action", code(ex));
    }

    @Test
    void overageCannotBeRecovered() {
        varianceRow(CashVarianceConstants.TYPE_OVERAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER, command(resolution("10", null, null), null)));

        assertEquals("error.msg.cash.variance.wrong.action", code(ex));
    }

    @Test
    void amountAboveWhatIsOutstandingIsRefused() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER, command(resolution("100.01", null, null), null)));

        assertEquals("error.msg.cash.variance.amount.exceeds.outstanding", code(ex));
        verify(this.journalEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void clearedVarianceCannotBeResolvedAgain() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_CLEARED, "0");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER, command(resolution("10", null, null), null)));

        assertEquals("error.msg.cash.variance.wrong.status", code(ex));
    }

    @Test
    void unknownVarianceIsNotFound() {
        assertThrows(CashVarianceService.CashVarianceNotFoundException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER, command(resolution("10", null, null), null)));
    }

    @Test
    void writeOffToTheShortagesAccountItselfIsRefused() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");
        when(this.glAccounts.findOneWithNotFoundDetection(22L)).thenReturn(this.shortages);

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.WRITEOFF, command(resolution("10", 22L, "x"), null)));

        assertEquals("error.msg.cash.variance.same.account", code(ex));
    }

    @Test
    void unknownParameterIsRefused() {
        assertThrows(UnsupportedParameterException.class, () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER,
                command("{\"amount\": \"10\", \"surprise\": true}", null)));
    }

    @Test
    void requireExistsFailsForAMissingVariance() {
        when(this.jdbc.queryForObject(startsWith("SELECT COUNT(*) FROM m_cashier_cash_variance"), eq(Long.class), eq(VARIANCE_ID)))
                .thenReturn(0L);

        assertThrows(CashVarianceService.CashVarianceNotFoundException.class, () -> this.service.requireExists(VARIANCE_ID));
    }

    @Test
    void theCountIsSettledThroughTheCashiersOwnTeller() {
        tillHolds("1000");
        this.service.close(CASHIER_ID, command(count("1000", null, null), null));
        final ArgumentCaptor<JsonCommand> settle = ArgumentCaptor.forClass(JsonCommand.class);
        verify(this.tellerWriteService).settleCashFromCashier(eq(CASHIER_ID), settle.capture());
        assertEquals(2L, settle.getValue().entityId());
        assertEquals(CASHIER_ID, settle.getValue().subentityId());
    }

    @Test
    void nothingIsPostedOnAClosedDate() {
        org.mockito.Mockito.doThrow(new GeneralPlatformDomainRuleException("error.msg.till.accounting.closed", "closed"))
                .when(this.postingDates).requireOpen(eq(this.office), any());
        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.close(CASHIER_ID, command(count("900", "Short", null), null)));
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");
        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.RECOVER, command(resolution("40", null, null), null)));
        verify(this.journalEntryRepository, never()).saveAndFlush(any());
        verify(this.tellerWriteService, never()).settleCashFromCashier(any(), any());
    }

    @Test
    void anExpectedAmountThatIsNoNumberIsAValidationError() {
        for (String wrong : List.of("\"abc\"", "{}", "[1, 2]")) {
            assertEquals(Set.of("expectedAmount"), failedParameters(assertThrows(PlatformApiDataValidationException.class,
                    () -> this.service.close(CASHIER_ID, command(count("900", "Short", wrong), null)))));
        }
        tillHolds("1000");
        this.service.close(CASHIER_ID, command(count("1000", null, "null"), null));
    }

    @Test
    void aWriteOffNeedsAnAccountThatTakesPostings() {
        varianceRow(CashVarianceConstants.TYPE_SHORTAGE, CashVarianceConstants.STATUS_APPROVED, "100");
        this.chosen.setDisabled(true);
        assertEquals("error.msg.cash.variance.account.not.usable", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.WRITEOFF, command(resolution("40", 30L, "Left"), null)))));
        this.chosen.setDisabled(false);
        this.chosen.setUsage(2);
        assertEquals("error.msg.cash.variance.account.not.usable", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.resolve(VARIANCE_ID, CashVarianceConstants.WRITEOFF, command(resolution("40", 30L, "Left"), null)))));
        verify(this.journalEntryRepository, never()).saveAndFlush(any());
    }
}
