/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. Licensed under the Apache License, Version 2.0.
 */
package org.apache.fineract.transactionbatch.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccountUsage;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrency;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrencyRepository;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsProduct;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountNotFoundException;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchAccountType;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.apache.fineract.transactionbatch.domain.TransactionBatchSide;
import org.apache.fineract.transactionbatch.exception.TransactionBatchRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransactionBatchAccountRulesTest {

    private static final long SAVINGS_ID = 42L;
    private static final long GL_ID = 10L;

    @Mock
    private GLAccountRepository glAccountRepository;
    @Mock
    private OrganisationCurrencyRepository currencyRepository;
    @Mock
    private SavingsAccountRepository savingsAccountRepository;
    @InjectMocks
    private TransactionBatchAccountRules rules;

    private static TransactionBatch batchInOffice(final long officeId) {
        final TransactionBatch batch = new TransactionBatch();
        batch.setOfficeId(officeId);
        return batch;
    }

    private static TransactionBatchItem line(final TransactionBatchAccountType type, final Long officeId) {
        final TransactionBatchItem item = new TransactionBatchItem();
        item.setAccountType(type.getValue());
        item.setOfficeId(officeId);
        item.setSavingsAccountId(SAVINGS_ID);
        return item;
    }

    private static GLAccount gl(final boolean disabled, final GLAccountUsage usage, final boolean manualEntriesAllowed) {
        return new GLAccount().setGlCode("1100").setDisabled(disabled).setUsage(usage.getValue())
                .setManualEntriesAllowed(manualEntriesAllowed);
    }

    private static void assertRule(final String code, final TransactionBatchRuleException ex) {
        assertEquals("error.msg.transactionbatch." + code, ex.getGlobalisationMessageCode());
    }

    /**
     * An active UGX savings deposit account on a cash-accounting product: passes every rule unless a test changes it.
     */
    private SavingsAccount postableSavings() {
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsProduct product = mock(SavingsProduct.class);
        lenient().when(account.isActive()).thenReturn(true);
        lenient().when(account.depositAccountType()).thenReturn(DepositAccountType.SAVINGS_DEPOSIT);
        lenient().when(account.savingsProduct()).thenReturn(product);
        lenient().when(product.isCashBasedAccountingEnabled()).thenReturn(true);
        lenient().when(account.getCurrency()).thenReturn(new MonetaryCurrency("UGX", 0, null));
        when(this.savingsAccountRepository.findById(SAVINGS_ID)).thenReturn(Optional.of(account));
        return account;
    }

    // ---- postingOfficeId ----

    @Test
    void glLinePostsInItsOwnBranch() {
        assertEquals(5L, this.rules.postingOfficeId(batchInOffice(1L), line(TransactionBatchAccountType.GL_ACCOUNT, 5L)));
        verifyNoInteractions(this.savingsAccountRepository);
    }

    @Test
    void glLineWithoutABranchPostsInTheBatchBranch() {
        assertEquals(1L, this.rules.postingOfficeId(batchInOffice(1L), line(TransactionBatchAccountType.GL_ACCOUNT, null)));
    }

    @Test
    void customerLinePostsInTheHolderBranchAndIgnoresTheLineBranch() {
        final SavingsAccount account = mock(SavingsAccount.class);
        when(account.officeId()).thenReturn(7L);
        when(this.savingsAccountRepository.findById(SAVINGS_ID)).thenReturn(Optional.of(account));

        assertEquals(7L, this.rules.postingOfficeId(batchInOffice(1L), line(TransactionBatchAccountType.SAVINGS_ACCOUNT, 5L)));
    }

    @Test
    void customerLineFallsBackToTheBatchBranchWhenTheHolderHasNone() {
        final SavingsAccount account = mock(SavingsAccount.class);
        // Mockito answers 0L for a Long method, so the null has to be stubbed.
        when(account.officeId()).thenReturn(null);
        when(this.savingsAccountRepository.findById(SAVINGS_ID)).thenReturn(Optional.of(account));

        assertEquals(1L, this.rules.postingOfficeId(batchInOffice(1L), line(TransactionBatchAccountType.SAVINGS_ACCOUNT, null)));
    }

    @Test
    void customerLineForAMissingAccountFails() {
        when(this.savingsAccountRepository.findById(SAVINGS_ID)).thenReturn(Optional.empty());

        assertThrows(SavingsAccountNotFoundException.class,
                () -> this.rules.postingOfficeId(batchInOffice(1L), line(TransactionBatchAccountType.SAVINGS_ACCOUNT, null)));
    }

    // ---- requirePostableGl ----

    @Test
    void enabledDetailGlWithManualEntriesIsPostable() {
        final GLAccount account = gl(false, GLAccountUsage.DETAIL, true);
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.of(account));

        assertSame(account, this.rules.requirePostableGl(GL_ID));
    }

    @Test
    void glIsRequired() {
        assertRule("gl.required", assertThrows(TransactionBatchRuleException.class, () -> this.rules.requirePostableGl(null)));
        verifyNoInteractions(this.glAccountRepository);
    }

    @Test
    void missingGlFails() {
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.empty());

        assertThrows(GLAccountNotFoundException.class, () -> this.rules.requirePostableGl(GL_ID));
    }

    @Test
    void disabledGlIsNotPostable() {
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.of(gl(true, GLAccountUsage.DETAIL, true)));

        assertRule("gl.not.postable", assertThrows(TransactionBatchRuleException.class, () -> this.rules.requirePostableGl(GL_ID)));
    }

    @Test
    void headerGlIsNotPostable() {
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.of(gl(false, GLAccountUsage.HEADER, true)));

        assertRule("gl.not.postable", assertThrows(TransactionBatchRuleException.class, () -> this.rules.requirePostableGl(GL_ID)));
    }

    @Test
    void glWithoutManualEntriesIsNotPostable() {
        when(this.glAccountRepository.findById(GL_ID)).thenReturn(Optional.of(gl(false, GLAccountUsage.DETAIL, false)));

        assertRule("gl.not.postable", assertThrows(TransactionBatchRuleException.class, () -> this.rules.requirePostableGl(GL_ID)));
    }

    // ---- requireOrganisationCurrency ----

    @Test
    void organisationCurrencyPasses() {
        when(this.currencyRepository.findOneByCode("UGX")).thenReturn(mock(OrganisationCurrency.class));

        this.rules.requireOrganisationCurrency("UGX");
    }

    @Test
    void unknownCurrencyFails() {
        assertRule("currency.not.organisation",
                assertThrows(TransactionBatchRuleException.class, () -> this.rules.requireOrganisationCurrency("KES")));
    }

    @Test
    void nullCurrencyFailsWithoutALookup() {
        assertRule("currency.not.organisation",
                assertThrows(TransactionBatchRuleException.class, () -> this.rules.requireOrganisationCurrency(null)));
        verifyNoInteractions(this.currencyRepository);
    }

    // ---- requireSavings ----

    @Test
    void postableSavingsAccountPassesForADebit() {
        final SavingsAccount account = postableSavings();

        assertSame(account, this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "UGX"));
        verify(account).validateForAccountBlock();
        verify(account).validateForDebitBlock();
        verify(account, never()).validateForCreditBlock();
    }

    @Test
    void creditChecksTheCreditBlockNotTheDebitBlock() {
        final SavingsAccount account = postableSavings();

        this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.CREDIT, "UGX");

        verify(account).validateForCreditBlock();
        verify(account, never()).validateForDebitBlock();
    }

    @Test
    void accrualAccountingIsEnoughWithoutCash() {
        final SavingsAccount account = postableSavings();
        when(account.savingsProduct().isCashBasedAccountingEnabled()).thenReturn(false);
        when(account.savingsProduct().isAccrualBasedAccountingEnabled()).thenReturn(true);

        assertSame(account, this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.CREDIT, "UGX"));
    }

    @Test
    void savingsIsRequired() {
        assertRule("savings.required", assertThrows(TransactionBatchRuleException.class,
                () -> this.rules.requireSavings(null, TransactionBatchSide.DEBIT, "UGX")));
        verifyNoInteractions(this.savingsAccountRepository);
    }

    @Test
    void missingSavingsAccountFails() {
        when(this.savingsAccountRepository.findById(SAVINGS_ID)).thenReturn(Optional.empty());

        assertThrows(SavingsAccountNotFoundException.class, () -> this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "UGX"));
    }

    @Test
    void inactiveSavingsAccountFails() {
        final SavingsAccount account = postableSavings();
        when(account.isActive()).thenReturn(false);

        assertRule("savings.not.active", assertThrows(TransactionBatchRuleException.class,
                () -> this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "UGX")));
    }

    @Test
    void termDepositAccountFails() {
        final SavingsAccount account = postableSavings();
        when(account.depositAccountType()).thenReturn(DepositAccountType.FIXED_DEPOSIT);

        assertRule("savings.not.deposit", assertThrows(TransactionBatchRuleException.class,
                () -> this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "UGX")));
    }

    @Test
    void productWithoutAccountingFails() {
        final SavingsAccount account = postableSavings();
        when(account.savingsProduct().isCashBasedAccountingEnabled()).thenReturn(false);
        when(account.savingsProduct().isAccrualBasedAccountingEnabled()).thenReturn(false);

        assertRule("savings.accounting", assertThrows(TransactionBatchRuleException.class,
                () -> this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "UGX")));
    }

    @Test
    void blockedAccountFailsBeforeTheSideCheck() {
        final SavingsAccount account = postableSavings();
        doThrow(new SavingsAccountBlockedException(SAVINGS_ID)).when(account).validateForAccountBlock();

        assertThrows(SavingsAccountBlockedException.class, () -> this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "UGX"));
        verify(account, never()).validateForDebitBlock();
    }

    @Test
    void crossCurrencyLineFails() {
        postableSavings();

        assertRule("cross.currency", assertThrows(TransactionBatchRuleException.class,
                () -> this.rules.requireSavings(SAVINGS_ID, TransactionBatchSide.DEBIT, "USD")));
    }
}
