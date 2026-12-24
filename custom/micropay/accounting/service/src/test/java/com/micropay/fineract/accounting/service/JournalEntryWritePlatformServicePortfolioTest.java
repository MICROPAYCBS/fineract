/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.accounting.service;

import static com.micropay.fineract.accounting.service.JournalEntryWritePlatformServiceManualEntryTest.assertSameReferences;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.journalentry.data.AccountingBridgeDataDTO;
import org.apache.fineract.accounting.journalentry.data.AccountingBridgeLoanTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.AdvancedMappingtDTO;
import org.apache.fineract.accounting.journalentry.data.ChargeTaxDetailDTO;
import org.apache.fineract.accounting.journalentry.data.ClientTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.LoanChargePaidByDTO;
import org.apache.fineract.accounting.journalentry.data.LoanDTO;
import org.apache.fineract.accounting.journalentry.data.SavingsDTO;
import org.apache.fineract.accounting.journalentry.data.SharesDTO;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException.GlJournalEntryInvalidReason;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForLoan;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForSavings;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForShares;
import org.apache.fineract.accounting.provisioning.domain.LoanProductProvisioningEntry;
import org.apache.fineract.accounting.provisioning.domain.ProvisioningEntry;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.investor.data.ExternalTransferStatus;
import org.apache.fineract.investor.domain.ExternalAssetOwner;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransfer;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.PortfolioProductType;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeTaxDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionToRepaymentScheduleMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.tax.domain.TaxComponent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

/** The entries that the system posts for loans, savings, shares, clients and provisioning. */
class JournalEntryWritePlatformServicePortfolioTest extends JournalEntryWriteServiceTestSupport {

    @Nested
    class Reversals {

        private JournalEntry debit;
        private JournalEntry credit;

        @BeforeEach
        void setUp() {
            this.debit = entry(1L, office, JournalEntryType.DEBIT, 1);
            this.credit = entry(2L, office, JournalEntryType.CREDIT, 1);
        }

        @Test
        void aReversedLoanTransactionIsMirroredUnderTheSameTransaction() {
            when(glJournalEntryRepository.findJournalEntries("L77", PortfolioProductType.LOAN.getValue())).thenReturn(List.of(debit, credit));

            underTest.createJournalEntryForReversedLoanTransaction(TODAY, "77", OFFICE_ID);

            final List<JournalEntry> saved = savedEntries();
            assertThat(saved).extracting(JournalEntry::getType, JournalEntry::getTransactionId, JournalEntry::getTransactionDate,
                    JournalEntry::getDescription).containsExactly(tuple(1, "L77", TODAY, "line 1"), tuple(2, "L77", TODAY, "line 2"));
            assertSameReferences(saved.get(0), debit);
            assertThat(saved.get(0).getEntityId()).isEqualTo(debit.getEntityId());
            assertThat(debit.isReversed()).isFalse();
        }

        @Test
        void aLoanTransactionWithoutEntriesSavesNothing() {
            when(glJournalEntryRepository.findJournalEntries("L77", PortfolioProductType.LOAN.getValue())).thenReturn(null).thenReturn(List.of());

            underTest.createJournalEntryForReversedLoanTransaction(TODAY, "77", OFFICE_ID);
            underTest.createJournalEntryForReversedLoanTransaction(TODAY, "77", OFFICE_ID);

            assertThat(savedEntries()).isEmpty();
        }

        @Test
        void aClosedPeriodStopsTheReversalOfALoanTransaction() {
            final GLClosure closure = mock(GLClosure.class);
            when(helper.getLatestClosureByBranch(OFFICE_ID)).thenReturn(closure);
            doThrow(new JournalEntryInvalidException(GlJournalEntryInvalidReason.ACCOUNTING_CLOSED, TODAY, null, null)).when(helper)
                    .checkForBranchClosures(closure, TODAY);

            assertThatThrownBy(() -> underTest.createJournalEntryForReversedLoanTransaction(TODAY, "77", OFFICE_ID))
                    .isInstanceOf(JournalEntryInvalidException.class);
            verifyNoInteractions(glJournalEntryRepository);
        }

        @Test
        void provisioningEntriesAreReversedOnTheGivenDate() {
            when(glJournalEntryRepository.findProvisioningJournalEntriesByEntityId(8L, 3)).thenReturn(List.of(debit, credit));

            assertThat(underTest.revertProvisioningJournalEntries(TODAY, 8L, 3)).isEqualTo("TXN");

            assertReversed("TXN", "Entry Id");
        }

        @Test
        void shareEntriesAreReversedUnderANewTransaction() {
            when(glJournalEntryRepository.findJournalEntries("SH5", PortfolioProductType.SHARES.getValue())).thenReturn(null);
            when(glJournalEntryRepository.findJournalEntries("SH6", PortfolioProductType.SHARES.getValue())).thenReturn(List.of());
            when(glJournalEntryRepository.findJournalEntries("SH7", PortfolioProductType.SHARES.getValue()))
                    .thenReturn(List.of(debit, credit));

            underTest.revertShareAccountJournalEntries(List.of(5L, 6L, 7L), TODAY);

            final String reversalId = debit.getReversalJournalEntry().getTransactionId();
            assertThat(reversalId).isNotEqualTo("TXN");
            assertReversed(reversalId, "id");
        }

        private void assertReversed(final String transactionId, final String idLabel) {
            for (final JournalEntry original : List.of(debit, credit)) {
                final JournalEntry reversal = original.getReversalJournalEntry();
                assertThat(original.isReversed()).isTrue();
                assertThat(savedEntries()).contains(original, reversal);
                assertThat(reversal.isDebitEntry()).isEqualTo(!original.isDebitEntry());
                assertThat(reversal.getTransactionId()).isEqualTo(transactionId);
                assertThat(reversal.getTransactionDate()).isEqualTo(TODAY);
                assertThat(reversal.isManualEntry()).isFalse();
                assertThat(reversal.getEntityId()).isEqualTo(original.getEntityId());
                assertThat(reversal.getDescription()).isEqualTo(
                        "Reversal entry for Journal Entry with " + idLabel + "  :" + original.getId() + " and transaction Id TXN");
                assertSameReferences(reversal, original);
            }
        }
    }

    @Nested
    class Provisioning {

        @Test
        void amountsAreAddedPerOfficeCurrencyAndAccount() {
            final Office other = office(OTHER_OFFICE_ID);
            final GLAccount liability = account(1L, GLAccountType.LIABILITY);
            final GLAccount expense = account(2L, GLAccountType.EXPENSE);
            final GLAccount otherExpense = account(3L, GLAccountType.EXPENSE);
            final Set<LoanProductProvisioningEntry> reserves = Set.of(reserve(office, "UGX", 10, liability, expense),
                    reserve(office, "UGX", 5, liability, expense), reserve(office, "UGX", 7, liability, otherExpense),
                    reserve(office, "USD", 3, liability, expense), reserve(other, "UGX", 2, liability, expense));
            final ProvisioningEntry entry = mock(ProvisioningEntry.class);
            when(entry.getLoanProductProvisioningEntries()).thenReturn(reserves);
            when(entry.getCreatedDate()).thenReturn(TODAY);
            when(entry.getId()).thenReturn(50L);

            assertThat(underTest.createProvisioningJournalEntries(entry)).isEqualTo("P50");

            verify(helper).createProvisioningCreditJournalEntry(TODAY, 50L, office, "UGX", liability, BigDecimal.valueOf(22));
            verify(helper).createProvisioningDebitJournalEntry(TODAY, 50L, office, "UGX", expense, BigDecimal.valueOf(15));
            verify(helper).createProvisioningDebitJournalEntry(TODAY, 50L, office, "UGX", otherExpense, BigDecimal.valueOf(7));
            verify(helper).createProvisioningCreditJournalEntry(TODAY, 50L, office, "USD", liability, BigDecimal.valueOf(3));
            verify(helper).createProvisioningDebitJournalEntry(TODAY, 50L, office, "USD", expense, BigDecimal.valueOf(3));
            verify(helper).createProvisioningCreditJournalEntry(TODAY, 50L, other, "UGX", liability, BigDecimal.valueOf(2));
            verify(helper).createProvisioningDebitJournalEntry(TODAY, 50L, other, "UGX", expense, BigDecimal.valueOf(2));
            verifyNoMoreInteractions(helper);
        }

        private LoanProductProvisioningEntry reserve(final Office office, final String currency, final int amount,
                final GLAccount liability, final GLAccount expense) {
            final LoanProductProvisioningEntry reserve = mock(LoanProductProvisioningEntry.class);
            when(reserve.getOffice()).thenReturn(office);
            when(reserve.getCurrencyCode()).thenReturn(currency);
            when(reserve.getReservedAmount()).thenReturn(BigDecimal.valueOf(amount));
            when(reserve.getLiabilityAccount()).thenReturn(liability);
            when(reserve.getExpenseAccount()).thenReturn(expense);
            return reserve;
        }
    }

    @Nested
    class OtherProducts {

        @Test
        void savingsEntriesAreFlushedOnceAfterTheyArePosted() {
            final Map<String, Object> data = accounting(true, false);
            final SavingsDTO savings = mock(SavingsDTO.class);
            final AccountingProcessorForSavings processor = mock(AccountingProcessorForSavings.class);
            when(helper.populateSavingsDtoFromMap(data, true, false)).thenReturn(savings);
            when(accountingProcessorForSavingsFactory.determineProcessor(savings)).thenReturn(processor);

            underTest.createJournalEntriesForSavings(data);

            final InOrder order = inOrder(processor, glJournalEntryRepository);
            order.verify(processor).createJournalEntriesForSavings(savings);
            order.verify(glJournalEntryRepository).flush();
        }

        @Test
        void savingsWithAccrualAccountingArePosted() {
            final Map<String, Object> data = accounting(false, true);
            final SavingsDTO savings = mock(SavingsDTO.class);
            final AccountingProcessorForSavings processor = mock(AccountingProcessorForSavings.class);
            when(helper.populateSavingsDtoFromMap(data, false, true)).thenReturn(savings);
            when(accountingProcessorForSavingsFactory.determineProcessor(savings)).thenReturn(processor);

            underTest.createJournalEntriesForSavings(data);

            verify(processor).createJournalEntriesForSavings(savings);
        }

        @Test
        void sharesArePostedWithCashAccounting() {
            final Map<String, Object> data = accounting(true, false);
            final SharesDTO shares = mock(SharesDTO.class);
            final AccountingProcessorForShares processor = mock(AccountingProcessorForShares.class);
            when(helper.populateSharesDtoFromMap(data, true, false)).thenReturn(shares);
            when(accountingProcessorForSharesFactory.determineProcessor(shares)).thenReturn(processor);

            underTest.createJournalEntriesForShares(data);

            verify(processor).createJournalEntriesForShares(shares);
        }

        @Test
        void productsWithoutAccountingPostNothing() {
            underTest.createJournalEntriesForSavings(accounting(false, false));
            underTest.createJournalEntriesForShares(accounting(false, false));
            underTest.createJournalEntriesForLoan(new AccountingBridgeDataDTO());
            underTest.createJournalEntriesForLoanTransaction(new AccountingBridgeDataDTO(), true);

            verifyNoInteractions(helper, glJournalEntryRepository);
        }

        @Test
        void clientTransactionsArePosted() {
            final Map<String, Object> data = Map.of("clientId", 1L);
            final ClientTransactionDTO transaction = mock(ClientTransactionDTO.class);
            when(helper.populateClientTransactionDtoFromMap(data)).thenReturn(transaction);

            underTest.createJournalEntriesForClientTransactions(data);

            verify(accountingProcessorForClientTransactions).createJournalEntriesForClientTransaction(transaction);
        }

        private Map<String, Object> accounting(final boolean cash, final boolean accrual) {
            return Map.of("cashBasedAccountingEnabled", cash, "accrualBasedAccountingEnabled", accrual);
        }
    }

    @Nested
    class AssetTransfers {

        private final Loan loan = mock(Loan.class);
        private final ExternalAssetOwner previousOwner = new ExternalAssetOwner();

        @Test
        void aSaleIsPostedWithThePreviousOwner() {
            final ExternalAssetOwnerTransfer sale = transfer(ExternalTransferStatus.ACTIVE);

            underTest.createJournalEntriesForExternalOwnerTransfer(loan, sale, previousOwner);

            verify(accountingService).createJournalEntriesForSaleAssetTransfer(loan, sale, previousOwner);
            verifyNoMoreInteractions(accountingService);
        }

        @Test
        void bothKindsOfBuybackArePostedAsBuyback() {
            for (final ExternalTransferStatus status : List.of(ExternalTransferStatus.BUYBACK,
                    ExternalTransferStatus.BUYBACK_INTERMEDIATE)) {
                final ExternalAssetOwnerTransfer buyback = transfer(status);

                underTest.createJournalEntriesForExternalOwnerTransfer(loan, buyback, previousOwner);

                verify(accountingService).createJournalEntriesForBuybackAssetTransfer(loan, buyback);
            }
            verifyNoMoreInteractions(accountingService);
        }

        private ExternalAssetOwnerTransfer transfer(final ExternalTransferStatus status) {
            final ExternalAssetOwnerTransfer transfer = new ExternalAssetOwnerTransfer();
            transfer.setStatus(status);
            return transfer;
        }
    }

    @Nested
    class LoanTransactions {

        private final Loan loan = mock(Loan.class);
        private final LoanTransaction transaction = mock(LoanTransaction.class);
        private final LoanProductRelatedDetail productDetail = mock(LoanProductRelatedDetail.class);
        private final AccountingProcessorForLoan processor = mock(AccountingProcessorForLoan.class);
        private final LoanDTO loanDto = mock(LoanDTO.class);

        @BeforeEach
        void setUp() {
            final LoanSummary summary = mock(LoanSummary.class);
            lenient().when(summary.getTotalInterestCharged()).thenReturn(BigDecimal.valueOf(40));
            lenient().when(this.loan.getId()).thenReturn(60L);
            lenient().when(this.loan.productId()).thenReturn(61L);
            lenient().when(this.loan.getOfficeId()).thenReturn(OFFICE_ID);
            lenient().when(this.loan.getCurrencyCode()).thenReturn("UGX");
            lenient().when(this.loan.getCurrency()).thenReturn(new MonetaryCurrency("UGX", 0, null));
            lenient().when(this.loan.getSummary()).thenReturn(summary);
            lenient().when(this.loan.getLoanProductRelatedDetail()).thenReturn(this.productDetail);
            lenient().when(this.loan.isPeriodicAccrualAccountingEnabledOnLoanProduct()).thenReturn(true);
            lenient().when(this.loan.getNetDisbursalAmount()).thenReturn(BigDecimal.valueOf(900));

            lenient().when(this.transaction.getLoan()).thenReturn(this.loan);
            lenient().when(this.transaction.getId()).thenReturn(77L);
            lenient().when(this.transaction.getOffice()).thenReturn(office);
            lenient().when(this.transaction.getTransactionDate()).thenReturn(TODAY);
            lenient().when(this.transaction.getAmount()).thenReturn(BigDecimal.valueOf(100));
            lenient().when(this.transaction.getPrincipalPortion()).thenReturn(BigDecimal.valueOf(80));
            lenient().when(this.transaction.getInterestPortion()).thenReturn(BigDecimal.valueOf(20));
            lenient().when(this.transaction.getLoanChargesPaid()).thenReturn(new HashSet<>());
            lenient().when(this.transaction.getLoanTransactionRelations()).thenReturn(new HashSet<>());
            lenient().when(this.transaction.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(new HashSet<>());
            type(LoanTransactionType.REPAYMENT);

            lenient().when(helper.populateLoanDtoFromDTO(any())).thenReturn(this.loanDto);
            lenient().when(accountingProcessorForLoanFactory.determineProcessor(this.loanDto)).thenReturn(this.processor);
        }

        @Test
        void aRepaymentIsPostedWithItsPortions() {
            final PaymentDetail payment = mock(PaymentDetail.class);
            final PaymentType paymentType = mock(PaymentType.class);
            when(paymentType.getId()).thenReturn(4L);
            when(payment.getPaymentType()).thenReturn(paymentType);
            when(transaction.getPaymentDetail()).thenReturn(payment);
            final Office servicingOffice = office(OTHER_OFFICE_ID);
            when(transaction.getTransactionOffice()).thenReturn(servicingOffice);

            final AccountingBridgeDataDTO posted = post(true, false);

            assertThat(posted.getLoanId()).isEqualTo(60L);
            assertThat(posted.getLoanProductId()).isEqualTo(61L);
            assertThat(posted.getOfficeId()).isEqualTo(OFFICE_ID);
            assertThat(posted.isAccountTransfer()).isTrue();
            assertThat(posted.isPeriodicAccrualBasedAccountingEnabled()).isTrue();
            assertThat(posted.isChargeOff()).isFalse();
            assertThat(posted.getWriteOffReasonCodeValue()).isNull();
            assertThat(posted.getBuydownFeeClassificationCodeValue()).isNull();
            final AccountingBridgeLoanTransactionDTO dto = only(posted);
            assertThat(dto.getId()).isEqualTo(77L);
            assertThat(dto.getOfficeId()).isEqualTo(OFFICE_ID);
            assertThat(dto.getTransactionOfficeId()).isEqualTo(OTHER_OFFICE_ID);
            assertThat(dto.getDate()).isEqualTo(TODAY);
            assertThat(dto.getAmount()).isEqualByComparingTo("100");
            assertThat(dto.getPrincipalPortion()).isEqualByComparingTo("80");
            assertThat(dto.getInterestPortion()).isEqualByComparingTo("20");
            assertThat(dto.getPaymentTypeId()).isEqualTo(4L);
            assertThat(dto.isLoanToLoanTransfer()).isFalse();
            assertThat(dto.getLoanChargeDTO()).isNull();
        }

        @Test
        void aLoanProductWithoutAccountingPostsNothing() {
            when(loan.isPeriodicAccrualAccountingEnabledOnLoanProduct()).thenReturn(false);

            underTest.createJournalEntriesForLoanTransaction(transaction, false, false);

            verifyNoInteractions(helper);
        }

        @Test
        void aTransferBetweenLoansIsMarked() {
            assertThat(only(post(false, true)).isLoanToLoanTransfer()).isTrue();
        }

        @Test
        void bridgeDataForATransferBetweenLoansIsMarked() {
            final AccountingBridgeLoanTransactionDTO dto = new AccountingBridgeLoanTransactionDTO();
            final AccountingBridgeDataDTO data = new AccountingBridgeDataDTO();
            data.setCashBasedAccountingEnabled(true);
            data.setNewLoanTransactions(List.of(dto));

            underTest.createJournalEntriesForLoanTransaction(data, false);
            assertThat(dto.isLoanToLoanTransfer()).isFalse();

            underTest.createJournalEntriesForLoanTransaction(data, true);
            assertThat(dto.isLoanToLoanTransfer()).isTrue();
        }

        @Test
        void aTransactionBeforeTheChargeOffIsNotPostedAsChargedOff() {
            when(loan.isChargedOff()).thenReturn(true);
            when(loan.getChargedOffOnDate()).thenReturn(TODAY.plusDays(1));

            assertThat(post(false, false).isChargeOff()).isFalse();
        }

        @Test
        void aTransactionOnTheChargeOffDateIsPostedAsChargedOff() {
            when(loan.isChargedOff()).thenReturn(true);
            when(loan.getChargedOffOnDate()).thenReturn(TODAY);

            assertThat(post(false, false).isChargeOff()).isTrue();
        }

        @Test
        void theWriteOffReasonIsPassedOn() {
            final CodeValue reason = codeValue(15L);
            when(loan.isClosedWrittenOff()).thenReturn(true);
            when(loan.getWriteOffReason()).thenReturn(reason);

            assertThat(post(false, false).getWriteOffReasonCodeValue().getReferenceValueId()).isEqualTo(15L);
        }

        @Test
        void amortizationIsSplitByTheClassificationOfTheFee() {
            when(transaction.isBuyDownFeeAmortization()).thenReturn(true);
            allocations();

            final AccountingBridgeDataDTO posted = post(false, false);

            assertAllocations(posted.getBuydownFeeClassificationCodeValue());
            assertThat(posted.getCapitalizedIncomeClassificationCodeValue()).isNull();
        }

        @Test
        void amortizationOfCapitalizedIncomeIsSplitByItsClassification() {
            when(transaction.isCapitalizedIncomeAmortization()).thenReturn(true);
            allocations();

            final AccountingBridgeDataDTO posted = post(false, false);

            assertAllocations(posted.getCapitalizedIncomeClassificationCodeValue());
            assertThat(posted.getBuydownFeeClassificationCodeValue()).isNull();
        }

        @Test
        void aChargebackWithoutAllocationRulesIsAllPrincipal() {
            type(LoanTransactionType.CHARGEBACK);

            final AccountingBridgeLoanTransactionDTO dto = only(post(false, false));

            assertThat(dto.getPrincipalPortion()).isEqualByComparingTo("100");
            assertThat(dto.getPrincipalPaid()).isNull();
        }

        @Test
        void anOverpaidChargebackPaysPrincipalWithoutASchedule() {
            type(LoanTransactionType.CHARGEBACK);
            when(transaction.getOverPaymentPortion()).thenReturn(BigDecimal.valueOf(30));

            final AccountingBridgeLoanTransactionDTO dto = only(post(false, false));

            assertThat(dto.getPrincipalPaid()).isEqualByComparingTo("30");
            assertThat(dto.getFeePaid()).isEqualByComparingTo("0");
            assertThat(dto.getPenaltyPaid()).isEqualByComparingTo("0");
        }

        @Test
        void anOverpaidChargebackPaysWhatTheScheduleShows() {
            type(LoanTransactionType.CHARGEBACK);
            when(transaction.getOverPaymentPortion()).thenReturn(BigDecimal.valueOf(30));
            final Set<LoanTransactionToRepaymentScheduleMapping> mappings = Set.of(mapping(10, 4, 1), mapping(12, null, 3));
            when(transaction.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(mappings);

            final AccountingBridgeLoanTransactionDTO dto = only(post(false, false));

            assertThat(dto.getPrincipalPaid()).isEqualByComparingTo("22");
            assertThat(dto.getFeePaid()).isEqualByComparingTo("4");
            assertThat(dto.getPenaltyPaid()).isEqualByComparingTo("4");
        }

        @Test
        void aChargeRefundNamesTheKindOfCharge() {
            type(LoanTransactionType.CHARGE_REFUND);
            when(transaction.getChargeRefundChargeType()).thenReturn("P");

            assertThat(only(post(false, false)).getChargeRefundChargeType()).isEqualTo("P");
        }

        @Test
        void aChargeAdjustmentNamesTheAdjustedCharge() {
            type(LoanTransactionType.CHARGE_ADJUSTMENT);
            final LoanCharge charge = loanCharge(true);
            final LoanTransactionRelation relation = LoanTransactionRelation.linkToCharge(transaction, charge,
                    LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT);
            when(transaction.getLoanTransactionRelations()).thenReturn(Set.of(relation));

            final AccountingBridgeLoanTransactionDTO dto = only(post(false, false));

            assertThat(dto.getLoanChargeDTO().getChargeId()).isEqualTo(90L);
            assertThat(dto.getLoanChargeDTO().isPenalty()).isTrue();
        }

        @Test
        void aPartPaymentOfAChargeCarriesItsShareOfTheTax() {
            final LoanCharge charge = loanCharge(false);
            when(charge.getId()).thenReturn(91L);
            when(charge.getAmount()).thenReturn(BigDecimal.valueOf(200));
            final List<LoanChargeTaxDetails> taxes = List.of(tax(charge, 36, account(70L, GLAccountType.LIABILITY)), tax(charge, 12, null));
            when(charge.getTaxDetails()).thenReturn(taxes);
            chargePaid(charge, 50);

            final LoanChargePaidByDTO paid = onlyCharge();

            assertThat(paid.getChargeId()).isEqualTo(90L);
            assertThat(paid.getLoanChargeId()).isEqualTo(91L);
            assertThat(paid.getIsPenalty()).isFalse();
            assertThat(paid.getAmount()).isEqualByComparingTo("50");
            assertThat(paid.getInstallmentNumber()).isEqualTo(2);
            assertThat(paid.getTaxDetails()).extracting(ChargeTaxDetailDTO::getCreditAccountId).containsExactly(70L);
            assertThat(paid.getTaxDetails().get(0).getAmount()).isEqualByComparingTo("9");
        }

        @Test
        void aChargeWithoutTaxCarriesNone() {
            final LoanCharge charge = loanCharge(false);
            when(charge.getAmount()).thenReturn(BigDecimal.valueOf(200));
            when(charge.getTaxDetails()).thenReturn(new ArrayList<>());
            chargePaid(charge, 50);

            assertThat(onlyCharge().getTaxDetails()).isEmpty();
        }

        private AccountingBridgeDataDTO post(final boolean accountTransfer, final boolean betweenLoans) {
            underTest.createJournalEntriesForLoanTransaction(this.transaction, accountTransfer, betweenLoans);
            final ArgumentCaptor<AccountingBridgeDataDTO> data = ArgumentCaptor.forClass(AccountingBridgeDataDTO.class);
            verify(helper).populateLoanDtoFromDTO(data.capture());
            verify(this.processor).createJournalEntriesForLoan(this.loanDto);
            return data.getValue();
        }

        private AccountingBridgeLoanTransactionDTO only(final AccountingBridgeDataDTO data) {
            assertThat(data.getNewLoanTransactions()).hasSize(1);
            return data.getNewLoanTransactions().get(0);
        }

        private LoanChargePaidByDTO onlyCharge() {
            try (MockedStatic<MoneyHelper> money = mockStatic(MoneyHelper.class)) {
                money.when(MoneyHelper::getMathContext).thenReturn(new MathContext(19, RoundingMode.HALF_EVEN));
                final List<LoanChargePaidByDTO> paid = only(post(false, false)).getLoanChargesPaid();
                assertThat(paid).hasSize(1);
                return paid.get(0);
            }
        }

        private void type(final LoanTransactionType type) {
            lenient().when(this.transaction.getTypeOf()).thenReturn(type);
        }

        private void allocations() {
            when(loanAmortizationAllocationMappingRepository.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(77L, 60L))
                    .thenReturn(List.of(allocation(1L, AmortizationType.AM, 10), allocation(2L, AmortizationType.AM_ADJ, 4)));
            final CodeValue classification = codeValue(16L);
            when(loanTransactionRepository.fetchClassificationCodeValueByTransactionId(1L)).thenReturn(classification);
            when(loanTransactionRepository.fetchClassificationCodeValueByTransactionId(eq(2L))).thenReturn(null);
        }

        private void assertAllocations(final List<AdvancedMappingtDTO> allocations) {
            assertThat(allocations).extracting(AdvancedMappingtDTO::getReferenceValueId, AdvancedMappingtDTO::getAmount)
                    .containsExactly(tuple(16L, BigDecimal.valueOf(10)), tuple(null, BigDecimal.valueOf(-4)));
        }

        private LoanAmortizationAllocationMapping allocation(final Long baseTransactionId, final AmortizationType type, final int amount) {
            return new LoanAmortizationAllocationMapping(60L, baseTransactionId, TODAY, 77L, type, BigDecimal.valueOf(amount));
        }

        private CodeValue codeValue(final Long id) {
            final CodeValue value = new CodeValue();
            ReflectionTestUtils.setField(value, "id", id);
            return value;
        }

        private LoanTransactionToRepaymentScheduleMapping mapping(final int principal, final Integer fee, final int penalty) {
            final LoanTransactionToRepaymentScheduleMapping mapping = mock(LoanTransactionToRepaymentScheduleMapping.class);
            when(mapping.getPrincipalPortion()).thenReturn(BigDecimal.valueOf(principal));
            when(mapping.getFeeChargesPortion()).thenReturn(fee == null ? null : BigDecimal.valueOf(fee));
            when(mapping.getPenaltyChargesPortion()).thenReturn(BigDecimal.valueOf(penalty));
            return mapping;
        }

        private LoanCharge loanCharge(final boolean penalty) {
            final Charge charge = mock(Charge.class);
            when(charge.getId()).thenReturn(90L);
            final LoanCharge loanCharge = mock(LoanCharge.class);
            when(loanCharge.getCharge()).thenReturn(charge);
            when(loanCharge.isPenaltyCharge()).thenReturn(penalty);
            return loanCharge;
        }

        private LoanChargeTaxDetails tax(final LoanCharge charge, final int amount, final GLAccount creditAccount) {
            final TaxComponent component = mock(TaxComponent.class);
            when(component.getCreditAccount()).thenReturn(creditAccount);
            return new LoanChargeTaxDetails(charge, component, BigDecimal.valueOf(amount));
        }

        private void chargePaid(final LoanCharge charge, final int amount) {
            final LoanChargePaidBy paidBy = mock(LoanChargePaidBy.class);
            when(paidBy.getLoanCharge()).thenReturn(charge);
            when(paidBy.getAmount()).thenReturn(BigDecimal.valueOf(amount));
            when(paidBy.getInstallmentNumber()).thenReturn(2);
            when(this.transaction.getLoanChargesPaid()).thenReturn(Set.of(paidBy));
        }
    }
}
