/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.cashpayout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.service.TillPostingDates;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.domain.GLAccountUsage;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderLine;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.domain.CashierRepository;
import org.apache.fineract.organisation.teller.domain.CashierTransaction;
import org.apache.fineract.organisation.teller.domain.CashierTransactionRepository;
import org.apache.fineract.organisation.teller.domain.CashierTxnType;
import org.apache.fineract.organisation.teller.domain.Teller;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.serialization.TellerCommandFromApiJsonDeserializer;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownValidator;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownWritePlatformService;
import org.apache.fineract.organisation.teller.service.TellerManagementReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Cash paid out of a till against an expense account, and cash paid in against an income, asset or liability account.
 * The ledger side is checked through the journal entries the service saves; the SQL is mocked.
 */
@ExtendWith(MockitoExtension.class)
class CashPayoutServiceTest {

    private static final long CASHIER_ID = 3L;
    private static final long PAYOUT_ID = 15L;
    private static final long TXN_ID = 70L;
    private static final long USER_ID = 7L;
    private static final long MAKER_ID = 8L;
    private static final long ACCOUNT_ID = 30L;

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
    private TellerCommandFromApiJsonDeserializer tellerDeserializer;
    @Mock
    private LegalTenderBreakdownValidator legalTenderValidator;
    @Mock
    private LegalTenderBreakdownWritePlatformService legalTenderWriteService;
    @Mock
    private TillPostingDates postingDates;

    private CashPayoutService service;
    private AppUser user;
    private Office office;
    private GLAccount tellerCash;
    private CashLegalTenderLine note500;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        this.service = new CashPayoutService(this.jdbc, this.context, new FromJsonHelper(), this.cashierRepository,
                this.cashierTxnRepository, this.journalEntryRepository, this.financialActivityAccounts, this.glAccounts,
                this.tellerReadService, this.tellerDeserializer, this.legalTenderValidator, this.legalTenderWriteService,
                this.postingDates);

        this.office = mock(Office.class);
        lenient().when(this.office.getId()).thenReturn(1L);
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
        final Cashier cashier = mock(Cashier.class);
        lenient().when(cashier.getTeller()).thenReturn(teller);
        lenient().when(cashier.getStaff()).thenReturn(staff);
        lenient().when(this.cashierRepository.findById(CASHIER_ID)).thenReturn(Optional.of(cashier));

        this.tellerCash = gl(20L, GLAccountType.ASSET);
        final FinancialActivityAccount mapping = mock(FinancialActivityAccount.class);
        lenient().when(mapping.getGlAccount()).thenReturn(this.tellerCash);
        lenient().when(this.financialActivityAccounts.findByFinancialActivityType(FinancialActivity.CASH_AT_TELLER.getValue()))
                .thenReturn(mapping);

        this.note500 = mock(CashLegalTenderLine.class);
        lenient().when(this.legalTenderValidator.validateAndBuildLinesRequired(any(), anyString(), any(), any(), any()))
                .thenReturn(List.of(this.note500));
        lenient().when(this.jdbc.queryForObject(startsWith("SELECT MAX(id) FROM m_cashier_cash_payout"), eq(Long.class), eq(CASHIER_ID)))
                .thenReturn(PAYOUT_ID);
        lenient().when(this.cashierTxnRepository.saveAndFlush(any(CashierTransaction.class))).thenAnswer(invocation -> {
            final CashierTransaction txn = invocation.getArgument(0);
            txn.setId(TXN_ID);
            return txn;
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static GLAccount gl(final long id, final GLAccountType type) {
        final GLAccount account = new GLAccount().setName("Account " + id).setType(type.getValue())
                .setUsage(GLAccountUsage.DETAIL.getValue()).setDisabled(false).setManualEntriesAllowed(true);
        account.setId(id);
        return account;
    }

    private GLAccount chosen(final GLAccountType type) {
        final GLAccount account = gl(ACCOUNT_ID, type);
        when(this.glAccounts.findOneWithNotFoundDetection(ACCOUNT_ID)).thenReturn(account);
        return account;
    }

    private static JsonCommand command(final String json, final Long commandId) {
        final JsonCommand command = mock(JsonCommand.class);
        lenient().when(command.json()).thenReturn(json);
        lenient().when(command.commandId()).thenReturn(commandId);
        return command;
    }

    /** A payout (payee) or pay-in (payer) body; null leaves a field out. */
    private static String body(final String party, final String partyName, final Object glAccountId, final String amount, final String note,
            final String reference) {
        final StringBuilder json = new StringBuilder("{\"currencyCode\": \"UGX\", \"txnAmount\": \"").append(amount)
                .append("\", \"txnDate\": \"2026-12-15\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"");
        if (glAccountId != null) {
            json.append(", \"glAccountId\": ").append(glAccountId instanceof String ? "\"" + glAccountId + "\"" : glAccountId);
        }
        if (partyName != null) {
            json.append(", \"").append(party).append("\": \"").append(partyName).append('"');
        }
        if (note != null) {
            json.append(", \"txnNote\": \"").append(note).append('"');
        }
        if (reference != null) {
            json.append(", \"reference\": \"").append(reference).append('"');
        }
        return json.append('}').toString();
    }

    private static String payout(final String amount) {
        return body("payee", "Boda rider", ACCOUNT_ID, amount, "Transport refund", "RCPT-9");
    }

    private static String payin(final String amount) {
        return body("payer", "Branch staff", ACCOUNT_ID, amount, "Advance repaid", null);
    }

    private void tillHolds(final String amount) {
        when(this.tellerReadService.retrieveCashierNetCash(CASHIER_ID, "UGX")).thenReturn(new BigDecimal(amount));
    }

    private void accountMappedCount(final int count) {
        when(this.jdbc.queryForObject(startsWith("SELECT (SELECT COUNT(*) FROM acc_gl_financial_activity_account"), eq(Integer.class),
                eq(ACCOUNT_ID), any(), eq(ACCOUNT_ID))).thenReturn(count);
    }

    private record Line(Long glAccountId, String side, BigDecimal amount, String reference) {

        static Line of(final GLAccount account, final JournalEntryType side, final String amount, final String reference) {
            return new Line(account.getId(), side.name(), new BigDecimal(amount), reference);
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof Line that && this.glAccountId.equals(that.glAccountId) && this.side.equals(that.side)
                    && this.amount.compareTo(that.amount) == 0 && java.util.Objects.equals(this.reference, that.reference);
        }

        @Override
        public int hashCode() {
            return this.glAccountId.hashCode() * 31 + this.side.hashCode();
        }
    }

    private List<Line> journal() {
        final ArgumentCaptor<JournalEntry> entries = ArgumentCaptor.forClass(JournalEntry.class);
        verify(this.journalEntryRepository, Mockito.times(2)).saveAndFlush(entries.capture());
        return entries.getAllValues().stream()
                .map(e -> new Line(e.getGlAccount().getId(),
                        e.isDebitEntry() ? JournalEntryType.DEBIT.name() : JournalEntryType.CREDIT.name(), e.getAmount(),
                        e.getReferenceNumber()))
                .toList();
    }

    /** The transaction ids of the journal entries saved so far, in order. */
    private List<String> journalTransactionIds() {
        final ArgumentCaptor<JournalEntry> entries = ArgumentCaptor.forClass(JournalEntry.class);
        verify(this.journalEntryRepository, Mockito.atLeastOnce()).saveAndFlush(entries.capture());
        return entries.getAllValues().stream().map(JournalEntry::getTransactionId).toList();
    }

    private CashierTransaction cashierTxn() {
        final ArgumentCaptor<CashierTransaction> txn = ArgumentCaptor.forClass(CashierTransaction.class);
        verify(this.cashierTxnRepository).saveAndFlush(txn.capture());
        return txn.getValue();
    }

    private List<Object> insertArgs() {
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbc).update(startsWith("INSERT INTO m_cashier_cash_payout "), args.capture());
        return java.util.Arrays.asList(args.getValue());
    }

    private static String code(final GeneralPlatformDomainRuleException ex) {
        return ex.getGlobalisationMessageCode();
    }

    private static Set<String> failedParameters(final PlatformApiDataValidationException ex) {
        return ex.getErrors().stream().map(ApiParameterError::getParameterName).collect(Collectors.toSet());
    }

    private void assertNothingPosted() {
        verify(this.cashierTxnRepository, never()).saveAndFlush(any());
        verify(this.journalEntryRepository, never()).saveAndFlush(any());
        verify(this.jdbc, never()).update(startsWith("INSERT"), any(Object[].class));
    }

    // ---- pay out

    @Test
    void payoutTakesCashOutOfTheTillAgainstTheExpense() {
        final GLAccount expense = chosen(GLAccountType.EXPENSE);
        tillHolds("500");

        final CommandProcessingResult result = this.service.payOut(CASHIER_ID, command(payout("200"), null));

        assertEquals(CASHIER_ID, result.getResourceId());
        assertEquals(PAYOUT_ID, result.getSubResourceId());
        assertEquals("Boda rider", result.getChanges().get("payee"));
        assertEquals(TXN_ID, result.getChanges().get("cashierTransactionId"));

        final CashierTransaction txn = cashierTxn();
        assertEquals(CashierTxnType.OUTWARD_CASH_TXN.getId(), txn.getTxnType());
        assertEquals(0, new BigDecimal("200").compareTo(txn.getTxnAmount()));
        assertEquals(CashPayoutConstants.CASHIER_TXN_ENTITY_TYPE, txn.getEntityType());
        assertEquals(PAYOUT_ID, txn.getEntityId());
        assertEquals("Pay out 15 to Boda rider: Transport refund", txn.getTxnNote());

        verify(this.note500).setSourceId(TXN_ID);
        verify(this.legalTenderWriteService).saveLines(List.of(this.note500));
        assertEquals(List.of(Line.of(expense, JournalEntryType.DEBIT, "200", "RCPT-9"),
                Line.of(this.tellerCash, JournalEntryType.CREDIT, "200", "RCPT-9")), journal());

        final List<Object> insert = insertArgs();
        assertEquals(CashPayoutConstants.DIRECTION_OUT, insert.get(0));
        assertEquals(USER_ID, insert.get(13)); // created_by
        assertEquals(null, insert.get(15)); // no approver
    }

    @Test
    void payoutCanTakeTheWholeTill() {
        chosen(GLAccountType.EXPENSE);
        tillHolds("200");

        this.service.payOut(CASHIER_ID, command(payout("200"), null));

        verify(this.cashierTxnRepository).saveAndFlush(any(CashierTransaction.class));
    }

    @Test
    void payoutAboveWhatTheTillHoldsIsRefused() {
        chosen(GLAccountType.EXPENSE);
        tillHolds("500");

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("500.01"), null)));

        assertEquals("error.msg.cash.payout.insufficient.cash", code(ex));
        assertNothingPosted();
    }

    @Test
    void payoutMustGoToAnExpenseAccount() {
        chosen(GLAccountType.INCOME);

        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)));

        assertEquals("error.msg.cash.payout.account.not.expense", code(ex));
        assertNothingPosted();
    }

    @Test
    void payoutToADisabledAccountIsRefused() {
        chosen(GLAccountType.EXPENSE).setDisabled(true);

        assertEquals("error.msg.cash.payout.account.not.usable", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)))));
    }

    @Test
    void payoutToAHeaderAccountIsRefused() {
        chosen(GLAccountType.EXPENSE).setUsage(GLAccountUsage.HEADER.getValue());

        assertEquals("error.msg.cash.payout.account.not.usable", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)))));
    }

    @Test
    void payoutToAnAccountWithoutManualEntriesIsRefused() {
        chosen(GLAccountType.EXPENSE).setManualEntriesAllowed(false);

        assertEquals("error.msg.cash.payout.account.not.usable", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)))));
    }

    @Test
    void payoutNeedsAnAccountAPayeeAndAReason() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.payOut(CASHIER_ID, command(body("payee", null, null, "200", null, null), null)));

        assertEquals(Set.of("glAccountId", "payee", "txnNote"), failedParameters(ex));
        assertNothingPosted();
    }

    @Test
    void payoutWithANonNumericAccountIsAValidationError() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.payOut(CASHIER_ID, command(body("payee", "Rider", "abc", "200", "Refund", null), null)));

        assertEquals(Set.of("glAccountId"), failedParameters(ex));
    }

    @Test
    void payoutRejectsTooLongAPayeeOrReference() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class, () -> this.service
                .payOut(CASHIER_ID, command(body("payee", "p".repeat(101), ACCOUNT_ID, "200", "Refund", "r".repeat(51)), null)));

        assertEquals(Set.of("payee", "reference"), failedParameters(ex));
    }

    @Test
    void payoutOfZeroIsRefused() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("0"), null)));

        assertEquals(Set.of("txnAmount"), failedParameters(ex));
    }

    @Test
    void payoutNeedsTheTellerCashAccountMapped() {
        chosen(GLAccountType.EXPENSE);
        tillHolds("500");
        when(this.financialActivityAccounts.findByFinancialActivityType(FinancialActivity.CASH_AT_TELLER.getValue())).thenReturn(null);

        assertEquals("error.msg.cash.payout.account.not.mapped", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)))));
        assertNothingPosted();
    }

    @Test
    void payoutFromATillInAnotherBranchIsOutOfScope() {
        final Office mine = mock(Office.class);
        when(mine.getHierarchy()).thenReturn(".1.");
        when(this.user.getOffice()).thenReturn(mine);
        when(this.office.getHierarchy()).thenReturn(".2.");

        assertEquals("error.msg.cash.payout.office.out.of.scope", code(assertThrows(GeneralPlatformDomainRuleException.class,
                () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)))));
    }

    @Test
    void payoutFromAnUnknownCashierIsNotFound() {
        assertThrows(CashierNotFoundException.class, () -> this.service.payOut(404L, command(payout("200"), null)));
    }

    @Test
    void underMakerCheckerTheMakerAsksAndTheCheckerApproves() {
        chosen(GLAccountType.EXPENSE);
        tillHolds("500");
        lenient().when(this.jdbc.queryForList(startsWith("SELECT maker_id"), eq(Long.class), eq(50L))).thenReturn(List.of(MAKER_ID));

        this.service.payOut(CASHIER_ID, command(payout("200"), 50L));

        final List<Object> insert = insertArgs();
        assertEquals(MAKER_ID, insert.get(13)); // created_by
        assertEquals(USER_ID, insert.get(15)); // approved_by
    }

    @Test
    void payoutWorksForLargeUserAndOfficeIds() {
        // The id used to be the time, user id and office id joined and read as a long: 20 digits here, which overflowed
        chosen(GLAccountType.EXPENSE);
        when(this.tellerReadService.retrieveCashierNetCash(CASHIER_ID, "UGX")).thenReturn(new BigDecimal("500"));
        when(this.user.getId()).thenReturn(1000L);
        when(this.office.getId()).thenReturn(100L);

        final CommandProcessingResult result = this.service.payOut(CASHIER_ID, command(payout("200"), null));

        final List<String> ids = journalTransactionIds();
        assertEquals(2, ids.size());
        assertEquals(ids.get(0), ids.get(1), "both sides of the entry share one transaction id");
        assertEquals(ids.get(0), result.getChanges().get("journalTransactionId"));
        assertTrue(ids.get(0).startsWith("CP-"), ids.get(0));
        assertTrue(ids.get(0).length() <= 50, ids.get(0));
    }

    @Test
    void eachPayoutGetsItsOwnTransactionId() {
        chosen(GLAccountType.EXPENSE);
        when(this.tellerReadService.retrieveCashierNetCash(CASHIER_ID, "UGX")).thenReturn(new BigDecimal("500"));

        this.service.payOut(CASHIER_ID, command(payout("100"), null));
        this.service.payOut(CASHIER_ID, command(payout("100"), null));

        final List<String> ids = journalTransactionIds();
        assertEquals(4, ids.size());
        assertNotEquals(ids.get(0), ids.get(2));
    }

    // ---- pay in

    @Test
    void payinPutsCashIntoTheTillAgainstTheAccount() {
        final GLAccount liability = chosen(GLAccountType.LIABILITY);
        accountMappedCount(0);

        final CommandProcessingResult result = this.service.payIn(CASHIER_ID, command(payin("300"), null));

        assertEquals("Branch staff", result.getChanges().get("payer"));
        final CashierTransaction txn = cashierTxn();
        assertEquals(CashierTxnType.INWARD_CASH_TXN.getId(), txn.getTxnType());
        assertEquals(CashPayoutConstants.PAYIN_CASHIER_TXN_ENTITY_TYPE, txn.getEntityType());
        assertEquals("Pay in 15 from Branch staff: Advance repaid", txn.getTxnNote());
        assertEquals(List.of(Line.of(this.tellerCash, JournalEntryType.DEBIT, "300", null),
                Line.of(liability, JournalEntryType.CREDIT, "300", null)), journal());
        assertEquals(CashPayoutConstants.DIRECTION_IN, insertArgs().get(0));
        // a pay-in never looks at what the till holds
        verifyNoInteractions(this.tellerReadService);
    }

    @Test
    void payinIntoAnExpenseAccountIsRefused() {
        chosen(GLAccountType.EXPENSE);

        assertEquals("error.msg.cash.payin.account.wrong.type", code(
                assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.payIn(CASHIER_ID, command(payin("300"), null)))));
        assertNothingPosted();
    }

    @Test
    void payinIntoAnAccountTheSystemPostsToIsRefused() {
        chosen(GLAccountType.ASSET);
        accountMappedCount(1);

        assertEquals("error.msg.cash.payin.account.mapped", code(
                assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.payIn(CASHIER_ID, command(payin("300"), null)))));
        assertNothingPosted();
    }

    @Test
    void payinNeedsAPayer() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.payIn(CASHIER_ID, command(body("payer", null, ACCOUNT_ID, "300", "Advance repaid", null), null)));

        assertEquals(Set.of("payer"), failedParameters(ex));
    }

    // ---- account lists

    @Test
    void expenseAccountsNeedPermission() {
        when(this.user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "CREATE_CASHPAYOUT", "READ_GLACCOUNT"))
                .thenReturn(true);

        assertThrows(NoAuthorizationException.class, () -> this.service.expenseAccounts());
    }

    @Test
    void payInAccountsNeedPermission() {
        when(this.user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "CREATE_CASHPAYIN", "READ_GLACCOUNT"))
                .thenReturn(true);

        assertThrows(NoAuthorizationException.class, () -> this.service.payInAccounts());
    }

    @Test
    void cashIsNotPaidOutOrTakenInOnAClosedDate() {
        Mockito.doThrow(new GeneralPlatformDomainRuleException("error.msg.till.accounting.closed", "closed")).when(this.postingDates)
                .requireOpen(this.office, LocalDate.of(2026, 12, 15));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.payOut(CASHIER_ID, command(payout("200"), null)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.payIn(CASHIER_ID, command(payin("200"), null)));
        assertNothingPosted();
    }

    @Test
    void valuesOfTheWrongKindAreValidationErrors() {
        final String object = payout("200").replace("\"Boda rider\"", "{\"a\": 1}");
        assertEquals(Set.of("payee"), failedParameters(
                assertThrows(PlatformApiDataValidationException.class, () -> this.service.payOut(CASHIER_ID, command(object, null)))));
        final String list = payout("200").replace("\"glAccountId\": " + ACCOUNT_ID, "\"glAccountId\": [1, 2]");
        assertEquals(Set.of("glAccountId"), failedParameters(
                assertThrows(PlatformApiDataValidationException.class, () -> this.service.payOut(CASHIER_ID, command(list, null)))));
        assertNothingPosted();
    }
}
