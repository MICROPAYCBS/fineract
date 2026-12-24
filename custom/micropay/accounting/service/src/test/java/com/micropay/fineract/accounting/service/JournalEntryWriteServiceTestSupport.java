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

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.serialization.JournalEntryCommandFromApiJsonDeserializer;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForLoanFactory;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForSavingsFactory;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForSharesFactory;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorHelper;
import org.apache.fineract.accounting.journalentry.service.CashBasedAccountingProcessorForClientTransactions;
import org.apache.fineract.accounting.rule.domain.AccountingRuleRepository;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchTransactionAccessService;
import org.apache.fineract.infrastructure.interbranch.service.InterBranchGlAccountReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.investor.domain.ExternalAssetOwnerRepository;
import org.apache.fineract.investor.service.AccountingService;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrencyRepositoryWrapper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.department.service.OfficeDepartmentMappingValidator;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** The journal entry write service with its collaborators mocked, one office, and a signed-in user. */
@ExtendWith(MockitoExtension.class)
abstract class JournalEntryWriteServiceTestSupport {

    static final LocalDate TODAY = LocalDate.of(2026, 7, 26);
    static final Long OFFICE_ID = 3L;
    static final Long OTHER_OFFICE_ID = 4L;

    @Mock
    GLClosureRepository glClosureRepository;
    @Mock
    GLAccountRepository glAccountRepository;
    @Mock
    JournalEntryRepository glJournalEntryRepository;
    @Mock
    OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    AccountingProcessorForLoanFactory accountingProcessorForLoanFactory;
    @Mock
    AccountingProcessorForSavingsFactory accountingProcessorForSavingsFactory;
    @Mock
    AccountingProcessorForSharesFactory accountingProcessorForSharesFactory;
    @Mock
    AccountingProcessorHelper helper;
    @Mock
    AccountingRuleRepository accountingRuleRepository;
    @Mock
    GLAccountReadPlatformService glAccountReadPlatformService;
    @Mock
    OrganisationCurrencyRepositoryWrapper organisationCurrencyRepository;
    @Mock
    PlatformSecurityContext context;
    @Mock
    PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    @Mock
    FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    @Mock
    CashBasedAccountingProcessorForClientTransactions accountingProcessorForClientTransactions;
    @Mock
    ConfigurationReadPlatformService configurationReadPlatformService;
    @Mock
    AccountingService accountingService;
    @Mock
    ExternalAssetOwnerRepository externalAssetOwnerRepository;
    @Mock
    LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    @Mock
    LoanTransactionRepository loanTransactionRepository;
    @Mock
    OfficeDepartmentMappingValidator officeDepartmentMappingValidator;
    @Mock
    InterBranchGlAccountReadService interBranchGlAccountReadService;
    @Mock
    CrossBranchTransactionAccessService crossBranchTransactionAccessService;

    @Mock
    AppUser user;

    final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    final Office office = office(OFFICE_ID);
    MicropayJournalEntryWritePlatformServiceJpaRepositoryImpl underTest;

    @BeforeEach
    void createService() {
        ThreadLocalContextUtil
                .setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY, BusinessDateType.COB_DATE, TODAY)));
        this.underTest = new MicropayJournalEntryWritePlatformServiceJpaRepositoryImpl(this.glClosureRepository, this.glAccountRepository,
                this.glJournalEntryRepository, this.officeRepositoryWrapper, this.accountingProcessorForLoanFactory,
                this.accountingProcessorForSavingsFactory, this.accountingProcessorForSharesFactory, this.helper,
                new JournalEntryCommandFromApiJsonDeserializer(this.fromJsonHelper), this.fromJsonHelper, this.accountingRuleRepository,
                this.glAccountReadPlatformService, this.organisationCurrencyRepository, this.context,
                this.paymentDetailWritePlatformService, this.financialActivityAccountRepositoryWrapper,
                this.accountingProcessorForClientTransactions, this.configurationReadPlatformService, this.accountingService,
                this.externalAssetOwnerRepository, this.loanAmortizationAllocationMappingRepository, this.loanTransactionRepository,
                this.officeDepartmentMappingValidator, this.interBranchGlAccountReadService, this.crossBranchTransactionAccessService);
        lenient().when(this.user.getId()).thenReturn(7L);
        lenient().when(this.user.getOffice()).thenReturn(this.office);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        lenient().when(this.officeRepositoryWrapper.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        final GlobalConfigurationPropertyData off = mock(GlobalConfigurationPropertyData.class);
        lenient().when(off.isEnabled()).thenReturn(false);
        lenient().when(this.configurationReadPlatformService.retrieveGlobalConfiguration(anyString())).thenReturn(off);
    }

    @AfterEach
    void clearContext() {
        ThreadLocalContextUtil.reset();
    }

    void turnOn(final String name) {
        final GlobalConfigurationPropertyData property = mock(GlobalConfigurationPropertyData.class);
        lenient().when(property.isEnabled()).thenReturn(true);
        lenient().when(this.configurationReadPlatformService.retrieveGlobalConfiguration(name)).thenReturn(property);
    }

    /** The entries that were saved, in order, each only once. */
    List<JournalEntry> savedEntries() {
        final ArgumentCaptor<JournalEntry> saved = ArgumentCaptor.forClass(JournalEntry.class);
        verify(this.helper, atLeast(0)).persistJournalEntry(saved.capture());
        return saved.getAllValues().stream().distinct().toList();
    }

    GLAccount storedAccount(final Long id, final GLAccountType type) {
        final GLAccount account = account(id, type);
        lenient().when(this.glAccountRepository.findById(id)).thenReturn(Optional.of(account));
        return account;
    }

    static GLAccount account(final Long id, final GLAccountType type) {
        final GLAccount account = new GLAccount().setName("Account " + id).setGlCode("GL-" + id).setType(type.getValue());
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    static Office office(final Long id) {
        final Office office = Office.headOffice("Office " + id, TODAY, null);
        ReflectionTestUtils.setField(office, "id", id);
        ReflectionTestUtils.setField(office, "hierarchy", ".1." + id + ".");
        return office;
    }

    /** An entry as the database holds it, with every reference that a reversal must keep. */
    static JournalEntry entry(final Long id, final Office office, final JournalEntryType type, final Integer entityType) {
        final JournalEntry entry = JournalEntry.createNew(office, null, account(id + 100, GLAccountType.ASSET), "UGX", "TXN",
                entityType == null, TODAY.minusDays(5), type, BigDecimal.TEN, "line " + id, entityType, entityType == null ? null : 8L,
                "REF", 11L, 12L, 13L, 14L, 9L);
        ReflectionTestUtils.setField(entry, "id", id);
        return entry;
    }

    JsonCommand command(final String json) {
        return command(json, null);
    }

    JsonCommand command(final String json, final String transactionId) {
        return JsonCommand.from(json, JsonParser.parseString(json), this.fromJsonHelper, "JOURNALENTRY", null, null, null, null, null, null,
                transactionId, "/journalentries", null, null, null, null, null);
    }
}
