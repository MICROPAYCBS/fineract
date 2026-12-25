/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.accounting.common.AccountingConstants.CashAccountsForSavings;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.data.SavingsTransactionDTO;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.service.SavingsEnumerations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InterBranchAccountingHelperTest {

    private static final long PRODUCT = 10L;
    private static final long PAYMENT_TYPE = 3L;

    private final AccountingProcessorHelper accounting = mock(AccountingProcessorHelper.class);
    private final InterBranchGlAccountReadService clearing = mock(InterBranchGlAccountReadService.class);
    private final InterBranchAccountingHelper underTest = new InterBranchAccountingHelper(clearing, accounting);
    private final Office teller = office(9L, "teller");
    private final Office home = office(5L, "home");
    private final List<String> entries = new ArrayList<>();

    @BeforeEach
    void setUp() {
        final GLAccount bridge = account("clearing");
        when(clearing.resolveClearingAccount(9L, 5L, "UGX")).thenReturn(bridge);
        link(CashAccountsForSavings.SAVINGS_REFERENCE.getValue(), "cash");
        link(CashAccountsForSavings.SAVINGS_CONTROL.getValue(), "savings");
        link(CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(), "overdraft");
        link(FinancialActivity.LIABILITY_TRANSFER.getValue(), "transfer");
        doAnswer(call -> entries.add(line("debit", call.getArguments()))).when(accounting).createDebitJournalEntryForSavings(any(), any(),
                any(GLAccount.class), any(), any(), any(), any());
        doAnswer(call -> entries.add(line("credit", call.getArguments()))).when(accounting).createCreditJournalEntryForSavings(any(), any(),
                any(GLAccount.class), any(), any(), any(), any());
    }

    @Test
    void aDepositPutsTheCashInTheTellersBranch() {
        book(SavingsAccountTransactionType.DEPOSIT, "0", false);

        assertEquals(List.of("debit teller cash 100", "credit teller clearing 100", "debit home clearing 100", "credit home savings 100"),
                entries);
    }

    @Test
    void aWithdrawalTakesTheCashFromTheTellersBranch() {
        book(SavingsAccountTransactionType.WITHDRAWAL, "0", false);

        assertEquals(List.of("debit home savings 100", "credit home clearing 100", "debit teller clearing 100", "credit teller cash 100"),
                entries);
    }

    @Test
    void theOverdrawnPartGoesToTheOverdraftOfTheHomeBranch() {
        book(SavingsAccountTransactionType.WITHDRAWAL, "40", false);

        assertEquals(List.of("debit home overdraft 40", "credit home clearing 40", "debit teller clearing 40", "credit teller cash 40",
                "debit home savings 60", "credit home clearing 60", "debit teller clearing 60", "credit teller cash 60"), entries);
    }

    @Test
    void aFullyOverdrawnTransactionLeavesTheSavingsBalanceAlone() {
        book(SavingsAccountTransactionType.DEPOSIT, "100", false);

        assertEquals(List.of("debit teller cash 100", "credit teller clearing 100", "debit home clearing 100", "credit home overdraft 100"),
                entries);
    }

    @Test
    void aTransferUsesTheTransferAccountInsteadOfCash() {
        book(SavingsAccountTransactionType.WITHDRAWAL, "0", true);

        assertEquals(
                List.of("debit home savings 100", "credit home clearing 100", "debit teller clearing 100", "credit teller transfer 100"),
                entries);
    }

    private void book(final SavingsAccountTransactionType type, final String overdraft, final boolean transfer) {
        underTest.createCrossBranchJournalEntriesForSavings(teller, home, "UGX", PRODUCT, 100L,
                new SavingsTransactionDTO(5L, PAYMENT_TYPE, "200", LocalDate.of(2026, 12, 25), SavingsEnumerations.transactionType(type),
                        new BigDecimal("100"), false, List.of(), List.of(), new BigDecimal(overdraft), transfer, List.of(), null));
    }

    private static String line(final String side, final Object... args) {
        return side + " " + ((Office) args[0]).getName() + " " + ((GLAccount) args[2]).getName() + " " + args[6];
    }

    private void link(final int type, final String name) {
        final GLAccount account = account(name);
        when(accounting.getLinkedGLAccountForSavingsProduct(PRODUCT, type, PAYMENT_TYPE)).thenReturn(account);
    }

    private static GLAccount account(final String name) {
        final GLAccount account = mock(GLAccount.class);
        when(account.getName()).thenReturn(name);
        return account;
    }

    private static Office office(final long id, final String name) {
        final Office office = mock(Office.class);
        when(office.getId()).thenReturn(id);
        when(office.getName()).thenReturn(name);
        return office;
    }
}
