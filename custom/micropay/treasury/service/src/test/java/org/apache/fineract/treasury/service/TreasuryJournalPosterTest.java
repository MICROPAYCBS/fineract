/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.treasury.domain.TreasuryEventType;
import org.apache.fineract.treasury.domain.TreasuryJournalEntryRepository;
import org.apache.fineract.treasury.domain.TreasuryPosting;
import org.apache.fineract.treasury.domain.TreasuryPostingRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.service.TreasuryPostingPlanner.Leg;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class TreasuryJournalPosterTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 16);
    private static final BigDecimal AMOUNT = new BigDecimal("250");

    private final OfficeRepositoryWrapper offices = mock(OfficeRepositoryWrapper.class);
    private final GLAccountRepositoryWrapper glAccounts = mock(GLAccountRepositoryWrapper.class);
    private final JournalEntryRepository journalEntries = mock(JournalEntryRepository.class);
    private final GLClosureRepository closures = mock(GLClosureRepository.class);
    private final TreasuryPostingRepository postings = mock(TreasuryPostingRepository.class);
    private final TreasuryJournalEntryRepository treasuryEntries = mock(TreasuryJournalEntryRepository.class);
    private final TreasuryJournalPoster poster = new TreasuryJournalPoster(this.offices, this.glAccounts, this.journalEntries,
            this.closures, this.postings, this.treasuryEntries);

    private final Office office = mock(Office.class);
    private final GLAccount bank = mock(GLAccount.class);
    private final GLAccount income = mock(GLAccount.class);
    private final List<JournalEntry> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        when(this.office.getId()).thenReturn(1L);
        when(this.bank.getId()).thenReturn(10L);
        when(this.income.getId()).thenReturn(20L);
        when(this.offices.findOneWithNotFoundDetection(1L)).thenReturn(this.office);
        when(this.glAccounts.findOneWithNotFoundDetection(10L)).thenReturn(this.bank);
        when(this.glAccounts.findOneWithNotFoundDetection(20L)).thenReturn(this.income);
        when(this.journalEntries.save(any(JournalEntry.class))).thenAnswer(call -> {
            this.saved.add(call.getArgument(0));
            return call.getArgument(0);
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void eachLegBecomesAnEntryUnderOneTransactionAndThePostingIsRecorded() {
        assertThat(post(TODAY, legs())).isEqualTo("TR-FXR-7");

        assertThat(this.saved).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.getTransactionId()).isEqualTo("TR-FXR-7");
            assertThat(entry.getTransactionDate()).isEqualTo(TODAY);
            assertThat(entry.getCurrencyCode()).isEqualTo("UGX");
            assertThat(entry.getAmount()).isEqualByComparingTo(AMOUNT);
        });
        assertThat(this.saved.get(0).isDebitEntry()).isTrue();
        assertThat(this.saved.get(0).getGlAccount()).isSameAs(this.bank);
        assertThat(this.saved.get(1).isDebitEntry()).isFalse();
        assertThat(this.saved.get(1).getGlAccount()).isSameAs(this.income);
        final ArgumentCaptor<TreasuryPosting> posting = ArgumentCaptor.forClass(TreasuryPosting.class);
        verify(this.postings).save(posting.capture());
        assertThat(posting.getValue().getEventType()).isEqualTo(TreasuryEventType.FX_REVALUATION);
        assertThat(posting.getValue().getEventId()).isEqualTo(7L);
        assertThat(posting.getValue().getTransactionId()).isEqualTo("TR-FXR-7");
    }

    @Test
    void legsThatDoNotBalanceAreRefused() {
        assertThatThrownBy(
                () -> post(TODAY,
                        List.of(new Leg(1L, 10L, JournalEntryType.DEBIT, AMOUNT),
                                new Leg(1L, 20L, JournalEntryType.CREDIT, new BigDecimal("249")))))
                .isInstanceOf(IllegalStateException.class);
        assertNothingPosted();
    }

    @Test
    void legsThatBalanceOnlyAcrossOfficesAreRefused() {
        assertThatThrownBy(() -> post(TODAY,
                List.of(new Leg(1L, 10L, JournalEntryType.DEBIT, AMOUNT), new Leg(2L, 20L, JournalEntryType.CREDIT, AMOUNT))))
                .isInstanceOf(IllegalStateException.class);
        assertNothingPosted();
    }

    @Test
    void aFutureDateIsRefused() {
        assertThatThrownBy(() -> post(TODAY.plusDays(1), legs())).isInstanceOf(TreasuryWorkflowException.class)
                .hasMessageContaining("business date");
        assertNothingPosted();
    }

    @Test
    void aClosedPeriodIsRefusedUpToAndIncludingTheClosingDate() {
        final GLClosure closure = mock(GLClosure.class);
        when(closure.getClosingDate()).thenReturn(TODAY.minusDays(3));
        when(this.closures.getLatestGLClosureByBranch(1L)).thenReturn(closure);

        assertThatThrownBy(() -> post(TODAY.minusDays(3), legs())).isInstanceOf(JournalEntryInvalidException.class);
        assertNothingPosted();
        assertThat(post(TODAY.minusDays(2), legs())).isEqualTo("TR-FXR-7");
    }

    @Test
    void headerAndDisabledAccountsAreRefused() {
        when(this.bank.isHeaderAccount()).thenReturn(true);
        assertThatThrownBy(() -> post(TODAY, legs())).isInstanceOf(TreasuryWorkflowException.class);
        when(this.bank.isHeaderAccount()).thenReturn(false);
        when(this.bank.isDisabled()).thenReturn(true);
        assertThatThrownBy(() -> post(TODAY, legs())).isInstanceOf(TreasuryWorkflowException.class);
        assertNothingPosted();
    }

    @Test
    void aReversalMirrorsEveryEntryAndMarksTheOriginals() {
        final JournalEntry debit = original(this.bank, JournalEntryType.DEBIT);
        final JournalEntry credit = original(this.income, JournalEntryType.CREDIT);
        when(this.treasuryEntries.findUnreversedByTransactionId("TR-FXR-7")).thenReturn(List.of(debit, credit));

        assertThat(this.poster.reverse(TreasuryEventType.FX_REVALUATION_REVERSAL, 7L, "TR-FXR-7", TODAY, "undo")).isEqualTo("TR-FXRX-7");

        final JournalEntry debitMirror = debit.getReversalJournalEntry();
        assertThat(debitMirror.isDebitEntry()).isFalse();
        assertThat(debitMirror.getGlAccount()).isSameAs(this.bank);
        assertThat(debitMirror.getAmount()).isEqualByComparingTo(AMOUNT);
        assertThat(debitMirror.getTransactionDate()).isEqualTo(TODAY);
        assertThat(credit.getReversalJournalEntry().isDebitEntry()).isTrue();
        assertThat(debit.isReversed()).isTrue();
        assertThat(credit.isReversed()).isTrue();
    }

    @Test
    void aTransactionWithNothingLeftToReverseIsRefused() {
        assertThatThrownBy(() -> this.poster.reverse(TreasuryEventType.FX_REVALUATION_REVERSAL, 7L, "TR-FXR-7", TODAY, "undo"))
                .isInstanceOf(TreasuryWorkflowException.class);
        assertNothingPosted();
    }

    private String post(final LocalDate date, final List<Leg> legs) {
        return this.poster.post(TreasuryEventType.FX_REVALUATION, 7L, "UGX", date, "test", null, legs);
    }

    private static List<Leg> legs() {
        return List.of(new Leg(1L, 10L, JournalEntryType.DEBIT, AMOUNT), new Leg(1L, 20L, JournalEntryType.CREDIT, AMOUNT));
    }

    private JournalEntry original(final GLAccount account, final JournalEntryType type) {
        return JournalEntry.createNew(this.office, null, account, "UGX", "TR-FXR-7", false, TODAY.minusDays(5), type, AMOUNT, "test", null,
                null, null, null, null, null, null);
    }

    private void assertNothingPosted() {
        assertThat(this.saved).isEmpty();
        verify(this.postings, never()).save(any());
    }
}
