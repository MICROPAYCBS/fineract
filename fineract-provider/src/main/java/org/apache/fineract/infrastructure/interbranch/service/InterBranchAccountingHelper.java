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

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.common.AccountingConstants.CashAccountsForSavings;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.data.ClientChargePaymentDTO;
import org.apache.fineract.accounting.journalentry.data.SavingsTransactionDTO;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class InterBranchAccountingHelper {

    private final InterBranchGlAccountReadService interBranchGlAccountReadService;
    private final AccountingProcessorHelper accountingProcessorHelper;

    public boolean isCrossBranch(final Long homeOfficeId, final Long transactionOfficeId) {
        return transactionOfficeId != null && homeOfficeId != null && !transactionOfficeId.equals(homeOfficeId);
    }

    public void validateBranchClosures(final Long servicingOfficeId, final Long homeOfficeId, final LocalDate transactionDate) {
        final GLClosure servicingClosure = this.accountingProcessorHelper.getLatestClosureByBranch(servicingOfficeId);
        final GLClosure homeClosure = this.accountingProcessorHelper.getLatestClosureByBranch(homeOfficeId);
        this.accountingProcessorHelper.checkForBranchClosures(servicingClosure, transactionDate);
        this.accountingProcessorHelper.checkForBranchClosures(homeClosure, transactionDate);
    }

    /**
     * Books a deposit or withdrawal made in another branch than the account's own. The money (cash, bank or transfer
     * account) moves in the servicing office and the customer's balance, or overdraft, changes in the home office. A
     * clearing bridge connects the two offices.
     */
    public void createCrossBranchJournalEntriesForSavings(final Office servicingOffice, final Office homeOffice, final String currencyCode,
            final Long savingsProductId, final Long savingsId, final SavingsTransactionDTO transaction) {
        final Long paymentTypeId = transaction.getPaymentTypeId();
        final boolean moneyComesIn = transaction.getTransactionType().isDeposit();
        final GLAccount moneyAccount = this.accountingProcessorHelper.getLinkedGLAccountForSavingsProduct(savingsProductId,
                transaction.isAccountTransfer() ? FinancialActivity.LIABILITY_TRANSFER.getValue()
                        : CashAccountsForSavings.SAVINGS_REFERENCE.getValue(),
                paymentTypeId);
        final BigDecimal overdraft = transaction.isOverdraftTransaction() ? transaction.getOverdraftAmount() : BigDecimal.ZERO;
        final BigDecimal balance = transaction.getAmount().subtract(overdraft);
        if (overdraft.signum() > 0) {
            createCrossBranchSavingsJournalReplacingReference(servicingOffice, homeOffice, currencyCode, moneyAccount,
                    CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(), moneyComesIn, savingsProductId, paymentTypeId, savingsId,
                    transaction.getTransactionId(), transaction.getTransactionDate(), overdraft, false);
        }
        if (balance.signum() > 0) {
            createCrossBranchSavingsJournalReplacingReference(servicingOffice, homeOffice, currencyCode, moneyAccount,
                    CashAccountsForSavings.SAVINGS_CONTROL.getValue(), moneyComesIn, savingsProductId, paymentTypeId, savingsId,
                    transaction.getTransactionId(), transaction.getTransactionDate(), balance, false);
        }
    }

    public void postLoanClearingBridge(final Office servicingOffice, final Office homeOffice, final String currencyCode, final Long loanId,
            final String transactionId, final LocalDate transactionDate, final BigDecimal amount, final boolean reversed) {

        final GLAccount clearingAccount = this.interBranchGlAccountReadService.resolveClearingAccount(servicingOffice.getId(),
                homeOffice.getId(), currencyCode);

        if (reversed) {
            this.accountingProcessorHelper.createDebitJournalEntryForLoan(homeOffice, currencyCode, clearingAccount, loanId, transactionId,
                    transactionDate, amount);
            this.accountingProcessorHelper.createCreditJournalEntryForLoan(servicingOffice, currencyCode, loanId, transactionId,
                    transactionDate, amount, clearingAccount);
        } else {
            this.accountingProcessorHelper.createCreditJournalEntryForLoan(servicingOffice, currencyCode, loanId, transactionId,
                    transactionDate, amount, clearingAccount);
            this.accountingProcessorHelper.createDebitJournalEntryForLoan(homeOffice, currencyCode, clearingAccount, loanId, transactionId,
                    transactionDate, amount);
        }
    }

    public void createCrossBranchRecoveryRepayment(final Office servicingOffice, final Office homeOffice, final String currencyCode,
            final int fundSourceAccountType, final int incomeAccountType, final Long loanProductId, final Long paymentTypeId,
            final Long loanId, final String transactionId, final LocalDate transactionDate, final BigDecimal amount) {

        this.accountingProcessorHelper.createCreditJournalEntryForLoan(homeOffice, currencyCode, incomeAccountType, loanProductId,
                paymentTypeId, loanId, transactionId, transactionDate, amount);
        this.accountingProcessorHelper.createDebitJournalEntryForLoan(servicingOffice, currencyCode, fundSourceAccountType, loanProductId,
                paymentTypeId, loanId, transactionId, transactionDate, amount);
        postLoanClearingBridge(servicingOffice, homeOffice, currencyCode, loanId, transactionId, transactionDate, amount, false);
    }

    public BigDecimal createCrossBranchClientChargePaymentCredits(final Office homeOffice, final String currencyCode, final Long clientId,
            final Long transactionId, final LocalDate transactionDate, final boolean isReversal,
            final java.util.List<ClientChargePaymentDTO> clientChargePaymentDTOs) {
        return this.accountingProcessorHelper.createCreditJournalEntryOrReversalForClientPayments(homeOffice, currencyCode, clientId,
                transactionId, transactionDate, isReversal, clientChargePaymentDTOs);
    }

    public void createCrossBranchClientChargePaymentFundSourceDebit(final Office servicingOffice, final String currencyCode,
            final Long clientId, final Long transactionId, final LocalDate transactionDate, final BigDecimal amount,
            final boolean isReversal, final boolean savingsFunded) {
        this.accountingProcessorHelper.createDebitJournalEntryOrReversalForClientChargePayments(servicingOffice, currencyCode, clientId,
                transactionId, transactionDate, amount, isReversal, savingsFunded);
    }

    /**
     * Posts a savings entry whose savings-reference side is {@code explicitAccount}. That account is booked at the
     * servicing office. The product contra account (savings control or overdraft portfolio control) is booked at the
     * home office. A clearing bridge connects the two offices.
     */
    public void createCrossBranchSavingsJournalReplacingReference(final Office servicingOffice, final Office homeOffice,
            final String currencyCode, final GLAccount explicitAccount, final int contraAccountType, final boolean debitExplicitAccount,
            final Long savingsProductId, final Long paymentTypeId, final Long savingsId, final String transactionId,
            final LocalDate transactionDate, final BigDecimal amount, final boolean isReversal) {
        final boolean debitExplicit = isReversal ? !debitExplicitAccount : debitExplicitAccount;
        final GLAccount contraAccount = this.accountingProcessorHelper.getLinkedGLAccountForSavingsProduct(savingsProductId,
                contraAccountType, paymentTypeId);
        final GLAccount clearingAccount = this.interBranchGlAccountReadService.resolveClearingAccount(servicingOffice.getId(),
                homeOffice.getId(), currencyCode);
        if (debitExplicit) {
            this.accountingProcessorHelper.createDebitJournalEntryForSavings(servicingOffice, currencyCode, explicitAccount, savingsId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createCreditJournalEntryForSavings(servicingOffice, currencyCode, clearingAccount, savingsId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createDebitJournalEntryForSavings(homeOffice, currencyCode, clearingAccount, savingsId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createCreditJournalEntryForSavings(homeOffice, currencyCode, contraAccount, savingsId,
                    transactionId, transactionDate, amount);
        } else {
            this.accountingProcessorHelper.createDebitJournalEntryForSavings(homeOffice, currencyCode, contraAccount, savingsId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createCreditJournalEntryForSavings(homeOffice, currencyCode, clearingAccount, savingsId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createDebitJournalEntryForSavings(servicingOffice, currencyCode, clearingAccount, savingsId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createCreditJournalEntryForSavings(servicingOffice, currencyCode, explicitAccount, savingsId,
                    transactionId, transactionDate, amount);
        }
    }

    public void postClientClearingBridge(final Office servicingOffice, final Office homeOffice, final String currencyCode,
            final Long clientId, final Long transactionId, final LocalDate transactionDate, final BigDecimal amount,
            final boolean reversed) {

        final GLAccount clearingAccount = this.interBranchGlAccountReadService.resolveClearingAccount(servicingOffice.getId(),
                homeOffice.getId(), currencyCode);

        if (reversed) {
            this.accountingProcessorHelper.createDebitJournalEntryForClientPayments(homeOffice, currencyCode, clearingAccount, clientId,
                    transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createCreditJournalEntryForClientPayments(servicingOffice, currencyCode, clearingAccount,
                    clientId, transactionId, transactionDate, amount);
        } else {
            this.accountingProcessorHelper.createCreditJournalEntryForClientPayments(servicingOffice, currencyCode, clearingAccount,
                    clientId, transactionId, transactionDate, amount);
            this.accountingProcessorHelper.createDebitJournalEntryForClientPayments(homeOffice, currencyCode, clearingAccount, clientId,
                    transactionId, transactionDate, amount);
        }
    }
}
