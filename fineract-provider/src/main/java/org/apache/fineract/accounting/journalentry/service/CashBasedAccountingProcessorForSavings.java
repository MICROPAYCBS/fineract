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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.accounting.journalentry.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.common.AccountingConstants.CashAccountsForSavings;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.common.SavingsInterestPostingLegs;
import org.apache.fineract.accounting.common.SavingsInterestPostingLegs.Leg;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.data.ChargePaymentDTO;
import org.apache.fineract.accounting.journalentry.data.SavingsDTO;
import org.apache.fineract.accounting.journalentry.data.SavingsTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.TaxPaymentDTO;
import org.apache.fineract.infrastructure.interbranch.service.InterBranchAccountingHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CashBasedAccountingProcessorForSavings implements AccountingProcessorForSavings {

    private final AccountingProcessorHelper helper;
    private final InterBranchAccountingHelper interBranchAccountingHelper;

    @Override
    public void createJournalEntriesForSavings(final SavingsDTO savingsDTO) {
        final GLClosure latestGLClosure = this.helper.getLatestClosureByBranch(savingsDTO.getOfficeId());
        final Long savingsProductId = savingsDTO.getSavingsProductId();
        final Long savingsId = savingsDTO.getSavingsId();
        final String currencyCode = savingsDTO.getCurrencyCode();
        for (final SavingsTransactionDTO savingsTransactionDTO : savingsDTO.getNewSavingsTransactions()) {
            final LocalDate transactionDate = savingsTransactionDTO.getTransactionDate();
            final String transactionId = savingsTransactionDTO.getTransactionId();
            final Office office = this.helper.getOfficeById(savingsTransactionDTO.getOfficeId());
            final Long paymentTypeId = savingsTransactionDTO.getPaymentTypeId();
            final BigDecimal amount = savingsTransactionDTO.getAmount();
            final BigDecimal overdraftAmount = savingsTransactionDTO.getOverdraftAmount();
            final List<ChargePaymentDTO> feePayments = savingsTransactionDTO.getFeePayments();
            final List<ChargePaymentDTO> penaltyPayments = savingsTransactionDTO.getPenaltyPayments();

            final Long homeOfficeId = savingsTransactionDTO.getOfficeId();
            final Long servicingOfficeId = savingsTransactionDTO.getTransactionOfficeId();
            final boolean crossBranch = this.interBranchAccountingHelper.isCrossBranch(homeOfficeId, servicingOfficeId);
            final Office homeOffice = crossBranch ? this.helper.getOfficeById(homeOfficeId) : office;
            final Office servicingOffice = crossBranch ? this.helper.getOfficeById(servicingOfficeId) : office;

            if (crossBranch) {
                this.interBranchAccountingHelper.validateBranchClosures(servicingOfficeId, homeOfficeId, transactionDate);
            } else {
                this.helper.checkForBranchClosures(latestGLClosure, transactionDate);
            }

            // a reversal undoes what was booked for the transaction, so it mirrors the stored entries instead of
            // rebuilding them from the rules below, which may not be the ones the transaction was booked with. Every
            // transaction is reversed this way, whatever its type, so the rules below only book originals
            // (Micropay: this also covers cross-branch and GL-substitution postings, as each stored entry keeps its
            // office)
            if (savingsTransactionDTO.isReversed()) {
                this.helper.createJournalEntriesForReversedSavingsTransaction(transactionId, transactionDate);
                continue;
            }
            // Micropay: the posting chain below still takes isReversal; only originals get here now
            final boolean isReversal = false;

            if (savingsTransactionDTO.getTransactionType().isGlToSavings() || savingsTransactionDTO.getTransactionType().isSavingsToGl()) {
                postGlAccountSubstitution(savingsTransactionDTO, crossBranch, servicingOffice, homeOffice, office, currencyCode,
                        savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, overdraftAmount, isReversal);
            } else if (savingsTransactionDTO.getTransactionType().isWithdrawal() && savingsTransactionDTO.isOverdraftTransaction()) {
                boolean isPositive = amount.subtract(overdraftAmount).compareTo(BigDecimal.ZERO) > 0;
                if (savingsTransactionDTO.isAccountTransfer()) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(), FinancialActivity.LIABILITY_TRANSFER.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, overdraftAmount, false);
                    if (isPositive) {
                        this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                                CashAccountsForSavings.SAVINGS_CONTROL.getValue(), FinancialActivity.LIABILITY_TRANSFER.getValue(),
                                savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate,
                                amount.subtract(overdraftAmount), false);
                    }
                } else {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(),
                            CashAccountsForSavings.SAVINGS_REFERENCE.getValue(), savingsProductId, paymentTypeId, savingsId, transactionId,
                            transactionDate, overdraftAmount, false);
                    if (isPositive) {
                        this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                                CashAccountsForSavings.SAVINGS_CONTROL.getValue(), CashAccountsForSavings.SAVINGS_REFERENCE.getValue(),
                                savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate,
                                amount.subtract(overdraftAmount), false);
                    }
                }
            } else if (savingsTransactionDTO.getTransactionType().isDeposit() && savingsTransactionDTO.isOverdraftTransaction()) {
                boolean isPositive = amount.subtract(overdraftAmount).compareTo(BigDecimal.ZERO) > 0;
                if (savingsTransactionDTO.isAccountTransfer()) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            FinancialActivity.LIABILITY_TRANSFER.getValue(), CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, overdraftAmount, false);
                    if (isPositive) {
                        this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                                FinancialActivity.LIABILITY_TRANSFER.getValue(), CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                                savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate,
                                amount.subtract(overdraftAmount), false);
                    }
                } else {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_REFERENCE.getValue(),
                            CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(), savingsProductId, paymentTypeId, savingsId,
                            transactionId, transactionDate, overdraftAmount, false);
                    if (isPositive) {
                        this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                                CashAccountsForSavings.SAVINGS_REFERENCE.getValue(), CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                                savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate,
                                amount.subtract(overdraftAmount), false);
                    }
                }
            }

            // Handle Deposits
            else if (savingsTransactionDTO.getTransactionType().isDeposit()) {
                if (crossBranch) {
                    if (savingsTransactionDTO.isAccountTransfer()) {
                        this.interBranchAccountingHelper.createCrossBranchCashBasedJournalEntriesForSavings(servicingOffice, homeOffice,
                                currencyCode, this.interBranchAccountingHelper.liabilityTransferAccountType(),
                                CashAccountsForSavings.SAVINGS_CONTROL.getValue(), savingsProductId, paymentTypeId, savingsId,
                                transactionId, transactionDate, amount, isReversal);
                    } else {
                        this.interBranchAccountingHelper.createCrossBranchCashBasedJournalEntriesForSavings(servicingOffice, homeOffice,
                                currencyCode, CashAccountsForSavings.SAVINGS_REFERENCE.getValue(),
                                CashAccountsForSavings.SAVINGS_CONTROL.getValue(), savingsProductId, paymentTypeId, savingsId,
                                transactionId, transactionDate, amount, isReversal);
                    }
                } else if (savingsTransactionDTO.isAccountTransfer()) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            FinancialActivity.LIABILITY_TRANSFER.getValue(), CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
                } else {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_REFERENCE.getValue(), CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
                }
            }

            // Handle Dividend pay outs
            else if (savingsTransactionDTO.getTransactionType().isDividendPayout()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                        FinancialActivity.PAYABLE_DIVIDENDS.getValue(), CashAccountsForSavings.SAVINGS_CONTROL.getValue(), savingsProductId,
                        paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
            }
            // Handle withdrawals
            else if (savingsTransactionDTO.getTransactionType().isWithdrawal()) {
                if (crossBranch) {
                    if (savingsTransactionDTO.isAccountTransfer()) {
                        this.interBranchAccountingHelper.createCrossBranchCashBasedJournalEntriesForSavings(servicingOffice, homeOffice,
                                currencyCode, CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                                this.interBranchAccountingHelper.liabilityTransferAccountType(), savingsProductId, paymentTypeId, savingsId,
                                transactionId, transactionDate, amount, isReversal);
                    } else {
                        this.interBranchAccountingHelper.createCrossBranchCashBasedJournalEntriesForSavings(servicingOffice, homeOffice,
                                currencyCode, CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                                CashAccountsForSavings.SAVINGS_REFERENCE.getValue(), savingsProductId, paymentTypeId, savingsId,
                                transactionId, transactionDate, amount, isReversal);
                    }
                } else if (savingsTransactionDTO.isAccountTransfer()) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_CONTROL.getValue(), FinancialActivity.LIABILITY_TRANSFER.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
                } else {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_CONTROL.getValue(), CashAccountsForSavings.SAVINGS_REFERENCE.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
                }
            }

            else if (savingsTransactionDTO.getTransactionType().isEscheat()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                        CashAccountsForSavings.SAVINGS_CONTROL.getValue(), CashAccountsForSavings.ESCHEAT_LIABILITY.getValue(),
                        savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
            }
            // Handle Interest Applications, from the rules the Post Interest job books them with
            else if (savingsTransactionDTO.getTransactionType().isInterestPosting()) {
                for (final Leg leg : SavingsInterestPostingLegs.legsFor(true, amount, overdraftAmount)) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode, leg.accountTypeToDebit(),
                            leg.accountTypeToCredit(), savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate,
                            leg.amount(), false);
                }
            }

            else if (savingsTransactionDTO.getTransactionType().isWithholdTax()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavingsTax(office, currencyCode,
                        CashAccountsForSavings.SAVINGS_CONTROL, CashAccountsForSavings.SAVINGS_REFERENCE, savingsProductId, paymentTypeId,
                        savingsId, transactionId, transactionDate, amount, false, savingsTransactionDTO.getTaxPayments());
            }

            // Handle Fees Deductions
            else if (savingsTransactionDTO.getTransactionType().isFeeDeduction() && savingsTransactionDTO.isOverdraftTransaction()) {
                final List<TaxPaymentDTO> overdraftTaxPayments = TaxPaymentDTO.share(savingsTransactionDTO.getTaxPayments(),
                        overdraftAmount, amount);
                boolean isPositive = amount.subtract(overdraftAmount).compareTo(BigDecimal.ZERO) > 0;
                // Is the Charge a penalty?
                if (penaltyPayments.size() > 0) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                            CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, CashAccountsForSavings.INCOME_FROM_PENALTIES,
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, overdraftAmount, false,
                            penaltyPayments, overdraftTaxPayments);
                    if (isPositive) {
                        this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                                CashAccountsForSavings.SAVINGS_CONTROL, CashAccountsForSavings.INCOME_FROM_PENALTIES, savingsProductId,
                                paymentTypeId, savingsId, transactionId, transactionDate, amount.subtract(overdraftAmount), false,
                                penaltyPayments, TaxPaymentDTO.remainder(savingsTransactionDTO.getTaxPayments(), overdraftTaxPayments));
                    }
                } else {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                            CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, CashAccountsForSavings.INCOME_FROM_FEES, savingsProductId,
                            paymentTypeId, savingsId, transactionId, transactionDate, overdraftAmount, false, feePayments,
                            overdraftTaxPayments);
                    if (isPositive) {
                        this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                                CashAccountsForSavings.SAVINGS_CONTROL, CashAccountsForSavings.INCOME_FROM_FEES, savingsProductId,
                                paymentTypeId, savingsId, transactionId, transactionDate, amount.subtract(overdraftAmount), false,
                                feePayments, TaxPaymentDTO.remainder(savingsTransactionDTO.getTaxPayments(), overdraftTaxPayments));
                    }
                }
            }

            else if (savingsTransactionDTO.getTransactionType().isFeeDeduction()) {
                // Is the Charge a penalty?
                if (penaltyPayments.size() > 0) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_CONTROL, CashAccountsForSavings.INCOME_FROM_PENALTIES, savingsProductId,
                            paymentTypeId, savingsId, transactionId, transactionDate, amount, false, penaltyPayments,
                            savingsTransactionDTO.getTaxPayments());
                } else {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_CONTROL, CashAccountsForSavings.INCOME_FROM_FEES, savingsProductId,
                            paymentTypeId, savingsId, transactionId, transactionDate, amount, false, feePayments,
                            savingsTransactionDTO.getTaxPayments());
                }
            }

            // Handle Transfers proposal
            else if (savingsTransactionDTO.getTransactionType().isInitiateTransfer()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                        CashAccountsForSavings.SAVINGS_CONTROL.getValue(), CashAccountsForSavings.TRANSFERS_SUSPENSE.getValue(),
                        savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
            }

            // Handle Transfer Withdrawal or Acceptance
            else if (savingsTransactionDTO.getTransactionType().isWithdrawTransfer()
                    || savingsTransactionDTO.getTransactionType().isApproveTransfer()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                        CashAccountsForSavings.TRANSFERS_SUSPENSE.getValue(), CashAccountsForSavings.SAVINGS_CONTROL.getValue(),
                        savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
            }

            // overdraft
            else if (savingsTransactionDTO.getTransactionType().isOverdraftInterest()) {
                // the client owes the overdrawn part, anything above zero comes out of the balance
                final BigDecimal overdrawn = savingsTransactionDTO.isOverdraftTransaction() ? overdraftAmount : BigDecimal.ZERO;
                if (overdrawn.compareTo(BigDecimal.ZERO) > 0) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(),
                            CashAccountsForSavings.INCOME_FROM_INTEREST.getValue(), savingsProductId, paymentTypeId, savingsId,
                            transactionId, transactionDate, overdrawn, false);
                }
                if (amount.compareTo(overdrawn) > 0) {
                    this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                            CashAccountsForSavings.SAVINGS_CONTROL.getValue(), CashAccountsForSavings.INCOME_FROM_INTEREST.getValue(),
                            savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount.subtract(overdrawn), false);
                }
            } else if (savingsTransactionDTO.getTransactionType().isWrittenoff()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavings(office, currencyCode,
                        CashAccountsForSavings.LOSSES_WRITTEN_OFF.getValue(), CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(),
                        savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, false);
            } else if (savingsTransactionDTO.getTransactionType().isOverdraftFee()) {
                this.helper.createCashBasedJournalEntriesAndReversalsForSavingsCharges(office, currencyCode,
                        CashAccountsForSavings.SAVINGS_REFERENCE, CashAccountsForSavings.INCOME_FROM_FEES, savingsProductId, paymentTypeId,
                        savingsId, transactionId, transactionDate, amount, false, feePayments);
            }
        }
    }

    private void postGlAccountSubstitution(final SavingsTransactionDTO savingsTransactionDTO, final boolean crossBranch,
            final Office servicingOffice, final Office homeOffice, final Office office, final String currencyCode,
            final Long savingsProductId, final Long paymentTypeId, final Long savingsId, final String transactionId,
            final LocalDate transactionDate, final BigDecimal amount, final BigDecimal overdraftAmount, final boolean isReversal) {
        final GLAccount explicitAccount = this.helper.getGLAccountById(savingsTransactionDTO.getGlAccountId());
        final boolean debitExplicitAccount = savingsTransactionDTO.getTransactionType().isGlToSavings();
        final Office postingOffice = crossBranch ? homeOffice : office;
        if (savingsTransactionDTO.isOverdraftTransaction()) {
            final boolean hasSavingsControlPortion = amount.subtract(overdraftAmount).compareTo(BigDecimal.ZERO) > 0;
            postGlAccountSubstitutionLeg(crossBranch, servicingOffice, postingOffice, currencyCode, explicitAccount,
                    CashAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(), debitExplicitAccount, savingsProductId, paymentTypeId,
                    savingsId, transactionId, transactionDate, overdraftAmount, isReversal);
            if (hasSavingsControlPortion) {
                postGlAccountSubstitutionLeg(crossBranch, servicingOffice, postingOffice, currencyCode, explicitAccount,
                        CashAccountsForSavings.SAVINGS_CONTROL.getValue(), debitExplicitAccount, savingsProductId, paymentTypeId, savingsId,
                        transactionId, transactionDate, amount.subtract(overdraftAmount), isReversal);
            }
        } else {
            postGlAccountSubstitutionLeg(crossBranch, servicingOffice, postingOffice, currencyCode, explicitAccount,
                    CashAccountsForSavings.SAVINGS_CONTROL.getValue(), debitExplicitAccount, savingsProductId, paymentTypeId, savingsId,
                    transactionId, transactionDate, amount, isReversal);
        }
    }

    private void postGlAccountSubstitutionLeg(final boolean crossBranch, final Office servicingOffice, final Office homeOffice,
            final String currencyCode, final GLAccount explicitAccount, final int contraAccountType, final boolean debitExplicitAccount,
            final Long savingsProductId, final Long paymentTypeId, final Long savingsId, final String transactionId,
            final LocalDate transactionDate, final BigDecimal amount, final boolean isReversal) {
        if (crossBranch) {
            this.interBranchAccountingHelper.createCrossBranchSavingsJournalReplacingReference(servicingOffice, homeOffice, currencyCode,
                    explicitAccount, contraAccountType, debitExplicitAccount, savingsProductId, paymentTypeId, savingsId, transactionId,
                    transactionDate, amount, isReversal);
        } else {
            this.helper.createSavingsJournalReplacingReference(homeOffice, currencyCode, explicitAccount, contraAccountType,
                    debitExplicitAccount, savingsProductId, paymentTypeId, savingsId, transactionId, transactionDate, amount, isReversal);
        }
    }
}
