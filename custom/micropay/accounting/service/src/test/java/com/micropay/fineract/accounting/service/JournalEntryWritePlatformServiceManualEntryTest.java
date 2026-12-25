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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import com.micropay.fineract.platform.configuration.MicropayGlobalConfigurationConstants;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.glaccount.data.GLAccountDataForLookup;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.exception.JournalEntriesNotFoundException;
import org.apache.fineract.accounting.rule.domain.AccountingRule;
import org.apache.fineract.accounting.rule.exception.AccountingRuleNotFoundException;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.investor.domain.ExternalAssetOwner;
import org.apache.fineract.investor.exception.ExternalAssetOwnerNotFoundException;
import org.apache.fineract.organisation.office.domain.Office;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

class JournalEntryWritePlatformServiceManualEntryTest extends JournalEntryWriteServiceTestSupport {

    private static final Long CASH = 21L;
    private static final Long BANK = 22L;
    private static final Long RENT = 23L;
    private static final Long CONTRA = 30L;
    private static final Integer DEBIT = JournalEntryType.DEBIT.getValue();
    private static final Integer CREDIT = JournalEntryType.CREDIT.getValue();

    private GLAccount cash;
    private GLAccount bank;

    @BeforeEach
    void setUp() {
        this.cash = storedAccount(CASH, GLAccountType.ASSET);
        this.bank = storedAccount(BANK, GLAccountType.ASSET);
        storedAccount(RENT, GLAccountType.EXPENSE);
    }

    @Nested
    class Create {

        @Test
        void savesEachLineUnderOneTransaction() {
            final CommandProcessingResult result = underTest.createJournalEntry(command(
                    entry("\"comments\":\"memo\",\"referenceNumber\":\"REF\"", line(CASH, 100, "\"comments\":\"till\""), line(BANK, 100))));

            final List<JournalEntry> saved = savedEntries();
            assertThat(result.getOfficeId()).isEqualTo(OFFICE_ID);
            assertThat(saved).extracting(e -> e.getGlAccount().getId(), JournalEntry::getType, JournalEntry::getDescription)
                    .containsExactly(tuple(CASH, DEBIT, "till"), tuple(BANK, CREDIT, null));
            assertThat(saved).allSatisfy(e -> {
                assertThat(e.getTransactionId()).isEqualTo(result.getTransactionId());
                assertThat(e.getOffice()).isSameAs(office);
                assertThat(e.getAmount()).isEqualByComparingTo("100");
                assertThat(e.isManualEntry()).isTrue();
                assertThat(e.getTransactionDate()).isEqualTo(TODAY);
                assertThat(e.getTransactionComment()).isEqualTo("memo");
                assertThat(e.getReferenceNumber()).isEqualTo("REF");
                assertThat(e.getEntityType()).isNull();
            });
        }

        @Test
        void largeUserAndBranchIdsStillGiveATransactionNumber() {
            lenient().when(user.getId()).thenReturn(1045L);
            ReflectionTestUtils.setField(office, "id", 521L);
            lenient().when(officeRepositoryWrapper.findOneWithNotFoundDetection(521L)).thenReturn(office);

            final CommandProcessingResult result = underTest.createJournalEntry(
                    command(entry("", line(CASH, 100), line(BANK, 100)).replace("\"officeId\":" + OFFICE_ID, "\"officeId\":521")));

            assertThat(result.getTransactionId()).matches("[0-9a-f]{19}");
        }

        @Test
        void entriesOfTheSameMomentGetDifferentTransactionNumbers() {
            final List<String> numbers = IntStream.range(0, 200)
                    .mapToObj(i -> underTest.createJournalEntry(command(entry("", line(CASH, 100), line(BANK, 100)))).getTransactionId())
                    .toList();

            assertThat(numbers).doesNotHaveDuplicates();
        }

        @Test
        void aFutureDateIsRefused() {
            assertRefused(entry("", line(CASH, 100), line(BANK, 100)).replace("26 July", "27 July"),
                    "error.msg.glJournalEntry.invalid.future.date");
        }

        @Test
        void aDateInAClosedPeriodIsRefusedAndTheDayAfterIsNot() {
            closedOn(TODAY);
            assertRefused(entry("", line(CASH, 100), line(BANK, 100)), "error.msg.glJournalEntry.invalid.accounting.closed");

            closedOn(TODAY.minusDays(1));
            underTest.createJournalEntry(command(entry("", line(CASH, 100), line(BANK, 100))));
            assertThat(savedEntries()).hasSize(2);
        }

        @Test
        void anEntryNeedsDebitsAndCredits() {
            assertRefused(header("") + ",\"debits\":[" + line(CASH, 100) + "]}", "error.msg.glJournalEntry.invalid.no.debits.or.credits");
            assertRefused(header("") + ",\"credits\":[" + line(CASH, 100) + "]}", "error.msg.glJournalEntry.invalid.no.debits.or.credits");
        }

        @Test
        void debitsAndCreditsMustBeEqual() {
            assertRefused(entry("", line(CASH, 100), line(BANK, 99)), "error.msg.glJournalEntry.invalid.mismatch.debits.credits");
        }

        @Test
        void aLineWithoutAnAmountIsRefused() {
            assertThatThrownBy(() -> underTest.createJournalEntry(command(entry("", "{\"glAccountId\":21}", line(BANK, 100)))))
                    .isInstanceOf(PlatformApiDataValidationException.class);
        }

        @Test
        void theSameAccountOnBothSidesIsRefused() {
            assertRefused(entry("", line(CASH, 100), line(CASH, 100)), "error.msg.glJournalEntry.invalid.debit.credit.same.account");
        }

        @Test
        void aDisabledAccountIsRefused() {
            bank.setDisabled(true);

            assertCode(() -> underTest.createJournalEntry(command(entry("", line(CASH, 100), line(BANK, 100)))),
                    "error.msg.glJournalEntry.invalid.account.disabled");
        }

        @Test
        void anAccountWithoutManualEntriesIsRefused() {
            cash.setManualEntriesAllowed(false);

            assertRefused(entry("", line(CASH, 100), line(BANK, 100)),
                    "error.msg.glJournalEntry.invalid.account.manual.adjustments.not.permitted");
        }

        @Test
        void anUnknownAccountIsNotFound() {
            assertThatThrownBy(() -> underTest.createJournalEntry(command(entry("", line(99L, 100), line(BANK, 100)))))
                    .isInstanceOf(GLAccountNotFoundException.class);
        }

        @Test
        void aDatabaseErrorIsReportedAsADataProblem() {
            when(helper.persistJournalEntry(any()))
                    .thenThrow(new DataIntegrityViolationException("could not save", new SQLException("broken")));

            assertThatThrownBy(() -> underTest.createJournalEntry(command(entry("", line(CASH, 100), line(BANK, 100)))))
                    .isInstanceOf(PlatformDataIntegrityException.class);
        }

        @Test
        void aDepartmentIsSavedAfterItIsCheckedForTheOffice() {
            underTest.createJournalEntry(command(entry("", line(RENT, 100, "\"departmentId\":9"), line(CASH, 100))));

            verify(officeDepartmentMappingValidator, times(1)).validateDepartmentAvailableForOffice(9L, OFFICE_ID, TODAY);
            assertThat(savedEntries()).extracting(JournalEntry::getDepartmentId).containsExactly(9L, null);
        }

        @Test
        void incomeAndExpenseLinesNeedADepartmentWhenTheSettingIsOn() {
            turnOn(MicropayGlobalConfigurationConstants.ENABLE_REQUIRE_DEPARTMENT_ON_MANUAL_JOURNAL_PL_LINES);

            assertRefused(entry("", line(RENT, 100), line(CASH, 100)), "error.msg.journalentry.department.required.for.pl.line");

            underTest.createJournalEntry(command(entry("", line(RENT, 100, "\"departmentId\":9"), line(CASH, 100))));
            assertThat(savedEntries()).hasSize(2);
        }
    }

    @Nested
    class OfficeAccess {

        private final String own = entry("", line(CASH, 100), line(BANK, 100));
        private final String otherOnLines = entry("", line(CASH, 100, "\"officeId\":4"), line(BANK, 100, "\"officeId\":4"));
        private final String otherInHeader = own.replace("\"officeId\":3", "\"officeId\":4");

        @BeforeEach
        void setUp() {
            final Office other = office(OTHER_OFFICE_ID);
            lenient().when(officeRepositoryWrapper.findOneWithNotFoundDetection(OTHER_OFFICE_ID)).thenReturn(other);
        }

        @Test
        void anotherBranchIsRefusedInTheHeaderAndOnTheLines() {
            for (final String json : List.of(otherInHeader, otherOnLines)) {
                assertThatThrownBy(() -> underTest.createJournalEntry(command(json))).isInstanceOf(NoAuthorizationException.class);
            }
            verify(helper, never()).persistJournalEntry(any());
        }

        @Test
        void anotherBranchIsAllowedWithCrossBranchAccess() {
            when(crossBranchTransactionAccessService.isCrossBranchTransactionEnabledForCurrentUser()).thenReturn(true);

            underTest.createJournalEntry(command(otherInHeader));

            assertThat(savedEntries()).hasSize(2).allSatisfy(e -> assertThat(e.getOffice().getId()).isEqualTo(OTHER_OFFICE_ID));
        }

        @Test
        void theOwnBranchAndTheBranchesBelowNeedNoCrossBranchAccess() {
            underTest.createJournalEntry(command(own));
            final Office headOffice = office(1L);
            ReflectionTestUtils.setField(headOffice, "hierarchy", ".");
            when(user.getOffice()).thenReturn(headOffice);
            underTest.createJournalEntry(command(otherInHeader));

            assertThat(savedEntries()).hasSize(4);
            verifyNoInteractions(crossBranchTransactionAccessService);
        }

        @Test
        void anEntryThatTouchesAnotherBranchCannotBeReversedOrRenarrated() {
            stored(entry(1L, office, JournalEntryType.DEBIT, null), entry(2L, office(OTHER_OFFICE_ID), JournalEntryType.CREDIT, null));

            for (final Runnable change : changes()) {
                assertThatThrownBy(change::run).isInstanceOf(NoAuthorizationException.class);
            }
            verify(helper, never()).persistJournalEntry(any());
        }

        @Test
        void anEntryOfAnotherBranchCanBeChangedWithCrossBranchAccess() {
            final Office other = office(OTHER_OFFICE_ID);
            stored(entry(1L, other, JournalEntryType.DEBIT, null), entry(2L, other, JournalEntryType.CREDIT, null));
            when(crossBranchTransactionAccessService.isCrossBranchTransactionEnabledForCurrentUser()).thenReturn(true);

            for (final Runnable change : changes()) {
                change.run();
            }

            assertThat(savedEntries()).hasSize(4);
        }

        @Test
        void anOpeningBalanceOfAnotherBranchIsRefused() {
            final GLAccount contra = storedAccount(CONTRA, GLAccountType.EQUITY);
            when(financialActivityAccountRepositoryWrapper.findByFinancialActivityTypeWithNotFoundDetection(300))
                    .thenReturn(FinancialActivityAccount.createNew(contra, 300));

            assertThatThrownBy(() -> underTest.defineOpeningBalance(command(otherInHeader))).isInstanceOf(NoAuthorizationException.class);
            verify(helper, never()).persistJournalEntry(any());
        }

        private void stored(final JournalEntry debit, final JournalEntry credit) {
            when(glJournalEntryRepository.findUnReversedManualJournalEntriesByTransactionId("TXN")).thenReturn(List.of(debit, credit));
            when(glJournalEntryRepository.findById(2L)).thenReturn(Optional.of(credit));
        }

        /** The three narration changes, and the reversal last because it closes the entry. */
        private List<Runnable> changes() {
            final String line = "{\"comments\":\"x\"}";
            return List.of(() -> underTest.updateJournalEntryNarration(command("{\"transactionComments\":\"x\"}", "TXN")),
                    () -> underTest.updateJournalEntryLineNarrations(command("{\"entries\":[{\"id\":1,\"comments\":\"x\"}]}", "TXN")),
                    () -> underTest.updateJournalEntryLineNarration(JsonCommand.from(line, JsonParser.parseString(line), fromJsonHelper,
                            "JOURNALENTRY", 2L, null, null, null, null, null, null, "/journalentries", null, null, null, null, null)),
                    () -> underTest.revertJournalEntry(command("{}", "TXN")));
        }
    }

    @Nested
    class AssetOwner {

        private final String json = entry("\"externalAssetOwner\":\"owner-1\"", line(CASH, 100), line(BANK, 100));

        @Test
        void isRefusedWhenTheSettingIsOff() {
            assertRefused(json, "error.msg.glJournalEntry.asset.externalization.not.enabled");
        }

        @Test
        void mustExist() {
            turnOn(GlobalConfigurationConstants.ASSET_EXTERNALIZATION_OF_NON_ACTIVE_LOANS);
            when(externalAssetOwnerRepository.findByExternalId(new ExternalId("owner-1"))).thenReturn(Optional.empty());

            assertThatThrownBy(() -> underTest.createJournalEntry(command(json))).isInstanceOf(ExternalAssetOwnerNotFoundException.class);
        }

        @Test
        void isLinkedToEveryLine() {
            turnOn(GlobalConfigurationConstants.ASSET_EXTERNALIZATION_OF_NON_ACTIVE_LOANS);
            final ExternalAssetOwner owner = new ExternalAssetOwner();
            when(externalAssetOwnerRepository.findByExternalId(new ExternalId("owner-1"))).thenReturn(Optional.of(owner));

            underTest.createJournalEntry(command(json));

            savedEntries().forEach(e -> verify(accountingService).createMappingToOwner(owner, e));
        }
    }

    @Nested
    class WithAnAccountingRule {

        private final AccountingRule rule = new AccountingRule();

        @BeforeEach
        void setUp() {
            ReflectionTestUtils.setField(this.rule, "id", 5L);
            lenient().when(accountingRuleRepository.findById(5L)).thenReturn(Optional.of(this.rule));
        }

        @Test
        void aRuleWithFixedAccountsTakesExactlyThoseAccounts() {
            this.rule.setAccountToDebit(cash).setAccountToCredit(bank);

            underTest.createJournalEntry(command(withRule(line(CASH, 100), line(BANK, 100))));

            assertThat(savedEntries()).extracting(e -> e.getGlAccount().getId(), JournalEntry::getType)
                    .containsExactlyInAnyOrder(tuple(CASH, DEBIT), tuple(BANK, CREDIT));
        }

        @Test
        void aRuleWithFixedAccountsRefusesAnotherAccount() {
            this.rule.setAccountToDebit(cash).setAccountToCredit(bank);

            assertRefused(withRule(line(CASH, 100), line(RENT, 100)), "error.msg.glJournalEntry.invalid.debit.or.credit.accounts");
        }

        @Test
        void aRuleWithFixedAccountsRefusesSeveralLinesOnOneSide() {
            this.rule.setAccountToDebit(cash).setAccountToCredit(bank);

            assertRefused(withRule(line(CASH, 100), line(BANK, 50) + "," + line(BANK, 50)),
                    "error.msg.glJournalEntry.invalid.debit.or.credit.accounts");
        }

        @Test
        void aRuleWithTagsTakesTheTaggedAccounts() {
            tagged(JournalEntryType.DEBIT, CASH);
            tagged(JournalEntryType.CREDIT, BANK, RENT);

            underTest.createJournalEntry(command(withRule(line(CASH, 100), line(BANK, 60) + "," + line(RENT, 40))));

            assertThat(savedEntries()).extracting(e -> e.getGlAccount().getId()).containsExactlyInAnyOrder(CASH, BANK, RENT);
        }

        @Test
        void aRuleWithTagsRefusesAnUntaggedCredit() {
            tagged(JournalEntryType.CREDIT, RENT);

            assertRefused(withRule(line(CASH, 100), line(BANK, 100)), "error.msg.glJournalEntry.invalid.credits");
        }

        @Test
        void aRuleWithTagsRefusesAnUntaggedDebit() {
            tagged(JournalEntryType.CREDIT, BANK);
            tagged(JournalEntryType.DEBIT, RENT);

            assertRefused(withRule(line(CASH, 100), line(BANK, 100)), "error.msg.glJournalEntry.invalid.debits");
        }

        @Test
        void anUnknownRuleIsNotFound() {
            when(accountingRuleRepository.findById(5L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> underTest.createJournalEntry(command(withRule(line(CASH, 100), line(BANK, 100)))))
                    .isInstanceOf(AccountingRuleNotFoundException.class);
        }

        private String withRule(final String debits, final String credits) {
            return entry("\"accountingRule\":5", debits, credits);
        }

        private void tagged(final JournalEntryType type, final Long... accounts) {
            when(glAccountReadPlatformService.retrieveAccountsByTagId(5L, type.getValue())).thenReturn(
                    Arrays.stream(accounts).map(id -> lookup(id)).toList());
        }
    }

    @Nested
    class Reverse {

        private JournalEntry debit;
        private JournalEntry credit;

        @BeforeEach
        void setUp() {
            this.debit = entry(1L, office, JournalEntryType.DEBIT, null);
            this.credit = entry(2L, office, JournalEntryType.CREDIT, null);
        }

        @Test
        void savesTheOppositeOfEachLineAndLinksIt() {
            when(glJournalEntryRepository.findUnReversedManualJournalEntriesByTransactionId("TXN")).thenReturn(List.of(debit, credit));

            final CommandProcessingResult result = underTest.revertJournalEntry(command("{}", "TXN"));

            assertThat(result.getTransactionId()).isNotEqualTo("TXN");
            for (final JournalEntry original : List.of(debit, credit)) {
                final JournalEntry reversal = original.getReversalJournalEntry();
                assertThat(original.isReversed()).isTrue();
                assertThat(savedEntries()).contains(original, reversal);
                assertThat(reversal.getTransactionId()).isEqualTo(result.getTransactionId());
                assertThat(reversal.isDebitEntry()).isEqualTo(!original.isDebitEntry());
                assertThat(reversal.getTransactionDate()).isEqualTo(original.getTransactionDate());
                assertThat(reversal.getDescription()).isEqualTo(
                        "Reversal entry for Journal Entry with Entry Id  :" + original.getId() + " and transaction Id TXN");
                assertSameReferences(reversal, original);
            }
        }

        @Test
        void keepsTheCommentOfTheUser() {
            when(glJournalEntryRepository.findUnReversedManualJournalEntriesByTransactionId("TXN")).thenReturn(List.of(debit, credit));

            underTest.revertJournalEntry(command("{\"comments\":\"wrong branch\"}", "TXN"));

            assertThat(debit.getReversalJournalEntry().getDescription()).isEqualTo("wrong branch");
            assertThat(credit.getReversalJournalEntry().getDescription()).isEqualTo("wrong branch");
        }

        @Test
        void aCommentThatIsTooLongIsRefused() {
            assertThatThrownBy(() -> underTest.revertJournalEntry(List.of(debit, credit), "x".repeat(501)))
                    .isInstanceOf(PlatformApiDataValidationException.class);
            assertThat(savedEntries()).isEmpty();
        }

        @Test
        void anUnknownOrReversedTransactionIsNotFound() {
            when(glJournalEntryRepository.findUnReversedManualJournalEntriesByTransactionId("TXN")).thenReturn(List.of());

            assertThatThrownBy(() -> underTest.revertJournalEntry(command("{}", "TXN")))
                    .isInstanceOf(JournalEntriesNotFoundException.class);
        }

        @Test
        void aClosureBeforeTheEntryDoesNotStopTheReversal() {
            closedOn(TODAY.minusDays(6));

            underTest.revertJournalEntry(List.of(debit, credit), null);

            assertThat(debit.isReversed()).isTrue();
        }
    }

    @Nested
    class OpeningBalance {

        @BeforeEach
        void setUp() {
            contra(storedAccount(CONTRA, GLAccountType.EQUITY));
        }

        @Test
        void eachLineIsBalancedAgainstTheContraAccount() {
            final CommandProcessingResult result = underTest
                    .defineOpeningBalance(command(entry("\"comments\":\"opening\"", line(CASH, 100), line(BANK, 100))));

            assertThat(savedEntries()).extracting(e -> e.getGlAccount().getId(), JournalEntry::getType, JournalEntry::getTransactionId,
                    JournalEntry::getTransactionComment).containsExactly(tuple(CASH, DEBIT, result.getTransactionId(), "opening"),
                            tuple(CONTRA, CREDIT, result.getTransactionId(), "opening"),
                            tuple(BANK, CREDIT, result.getTransactionId(), "opening"),
                            tuple(CONTRA, DEBIT, result.getTransactionId(), "opening"));
        }

        @Test
        void aNewOpeningBalanceReversesTheOldOne() {
            final JournalEntry old = entry(1L, office, JournalEntryType.DEBIT, null);
            when(glJournalEntryRepository.findNonReversedContraTransactionIds(CONTRA, OFFICE_ID)).thenReturn(List.of("OLD"));
            when(glJournalEntryRepository.findUnReversedManualJournalEntriesByTransactionId("OLD")).thenReturn(List.of(old));

            underTest.defineOpeningBalance(command(entry("", line(CASH, 100), line(BANK, 100))));

            assertThat(old.isReversed()).isTrue();
            assertThat(old.getReversalJournalEntry().getDescription()).isEqualTo("defining opening balance");
        }

        @Test
        void isRefusedOnceOtherEntriesExist() {
            when(glJournalEntryRepository.findNonContraTransactionIds(CONTRA)).thenReturn(List.of("TXN"));

            assertOpeningRefused(entry("", line(CASH, 100), line(BANK, 100)), "error.msg.journalentry.defining.openingbalance.not.allowed");
        }

        @Test
        void isRefusedForSeveralOffices() {
            assertOpeningRefused(entry("", line(CASH, 100, "\"officeId\":4"), line(BANK, 100)),
                    "error.msg.glJournalEntry.openingbalance.single.office.only");
        }

        @Test
        void isRefusedWhenTheLinesNameAnotherOfficeThanTheHeader() {
            assertOpeningRefused(entry("", line(CASH, 100, "\"officeId\":4"), line(BANK, 100, "\"officeId\":4")),
                    "error.msg.glJournalEntry.openingbalance.single.office.only");
        }

        @Test
        void theLinesMayNameTheOfficeOfTheHeader() {
            underTest.defineOpeningBalance(command(entry("", line(CASH, 100, "\"officeId\":3"), line(BANK, 100, "\"officeId\":3"))));

            assertThat(savedEntries()).hasSize(4).allSatisfy(e -> assertThat(e.getOffice()).isSameAs(office));
        }

        @Test
        void needsAContraAccount() {
            contra(new GLAccount());

            assertOpeningRefused(entry("", line(CASH, 100), line(BANK, 100)),
                    "error.msg.financial.activity.mapping.opening.balance.contra.account.cannot.be.null");
        }

        @Test
        void theContraAccountMustBeAnEquityAccount() {
            contra(storedAccount(CONTRA, GLAccountType.ASSET));

            assertOpeningRefused(entry("", line(CASH, 100), line(BANK, 100)),
                    "error.msg.configuration.opening.balance.contra.account.value.is.invalid.account.type");
        }

        @Test
        void aDatabaseErrorIsReportedAsADataProblem() {
            doThrow(new DataIntegrityViolationException("could not save", new SQLException("broken"))).when(helper)
                    .persistJournalEntry(any());

            assertThatThrownBy(() -> underTest.defineOpeningBalance(command(entry("", line(CASH, 100), line(BANK, 100)))))
                    .isInstanceOf(PlatformDataIntegrityException.class);
        }

        private void contra(final GLAccount account) {
            lenient().when(financialActivityAccountRepositoryWrapper.findByFinancialActivityTypeWithNotFoundDetection(300))
                    .thenReturn(FinancialActivityAccount.createNew(account, 300));
        }

        private void assertOpeningRefused(final String json, final String code) {
            assertThatThrownBy(() -> underTest.defineOpeningBalance(command(json))).isInstanceOf(GeneralPlatformDomainRuleException.class)
                    .hasFieldOrPropertyWithValue("globalisationMessageCode", code);
            verify(helper, never()).persistJournalEntry(any());
        }
    }

    private static GLAccountDataForLookup lookup(final Long id) {
        final GLAccountDataForLookup account = new GLAccountDataForLookup();
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    static void assertSameReferences(final JournalEntry reversal, final JournalEntry original) {
        assertThat(reversal)
                .usingRecursiveComparison().comparingOnlyFields("office", "glAccount", "currencyCode", "amount", "referenceNumber",
                        "loanTransactionId", "savingsTransactionId", "clientTransactionId", "shareTransactionId", "departmentId")
                .isEqualTo(original);
    }

    private void assertRefused(final String json, final String code) {
        assertCode(() -> this.underTest.createJournalEntry(command(json)), code);
        verify(this.helper, never()).persistJournalEntry(any());
    }

    private static void assertCode(final ThrowingCallable call, final String code) {
        assertThatThrownBy(call).hasFieldOrPropertyWithValue("globalisationMessageCode", code);
    }

    private void closedOn(final LocalDate date) {
        final GLClosure closure = mock(GLClosure.class);
        when(closure.getClosingDate()).thenReturn(date);
        when(this.glClosureRepository.getLatestGLClosureByBranch(OFFICE_ID)).thenReturn(closure);
    }

    private static String header(final String more) {
        return "{\"officeId\":" + OFFICE_ID + ",\"transactionDate\":\"26 July 2026\",\"currencyCode\":\"UGX\",\"locale\":\"en\","
                + "\"dateFormat\":\"dd MMMM yyyy\"" + (more.isEmpty() ? "" : "," + more);
    }

    private static String entry(final String more, final String debits, final String credits) {
        return header(more) + ",\"debits\":[" + debits + "],\"credits\":[" + credits + "]}";
    }

    private static String line(final Long account, final int amount) {
        return "{\"glAccountId\":" + account + ",\"amount\":" + BigDecimal.valueOf(amount) + "}";
    }

    private static String line(final Long account, final int amount, final String more) {
        return "{\"glAccountId\":" + account + ",\"amount\":" + amount + "," + more + "}";
    }
}
