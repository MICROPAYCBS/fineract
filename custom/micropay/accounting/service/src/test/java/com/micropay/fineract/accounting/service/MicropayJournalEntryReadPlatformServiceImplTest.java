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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.accounting.common.AccountingEnumerations;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.data.GLAccountData;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.data.JournalEntryAssociationParametersData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.data.JournalEntrySource;
import org.apache.fineract.accounting.journalentry.data.OfficeOpeningBalancesData;
import org.apache.fineract.accounting.journalentry.exception.JournalEntriesNotFoundException;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MicropayJournalEntryReadPlatformServiceImplTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 7, 26);
    private static final LocalDate FROM = LocalDate.of(2026, 7, 1);
    private static final LocalDate TO = LocalDate.of(2026, 7, 31);
    private static final Long OFFICE_ID = 3L;
    private static final Long CONTRA_ID = 30L;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private GLAccountReadPlatformService glAccountReadPlatformService;
    @Mock
    private OfficeReadPlatformService officeReadPlatformService;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @InjectMocks
    private MicropayJournalEntryReadPlatformServiceImpl underTest;

    private final List<Query> queries = new ArrayList<>();
    private final List<Page<JournalEntryData>> pages = new ArrayList<>();

    private record Query(String sql, List<Object> args, RowMapper<JournalEntryData> mapper) {

        String conditions() {
            final int where = this.sql.indexOf(" where ");
            final int order = this.sql.indexOf(" order by ");
            return where < 0 ? "" : StringUtils.normalizeSpace(this.sql.substring(where, order < 0 ? this.sql.length() : order));
        }

        String order() {
            return StringUtils.normalizeSpace(this.sql.substring(this.sql.indexOf(" order by ")));
        }
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil
                .setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY, BusinessDateType.COB_DATE, TODAY)));
        lenient().when(this.sqlGenerator.calcFoundRows()).thenReturn("");
        lenient().when(this.sqlGenerator.limit(anyInt())).thenAnswer(call -> "LIMIT " + call.getArgument(0));
        lenient().when(this.sqlGenerator.limit(anyInt(), anyInt()))
                .thenAnswer(call -> "LIMIT " + call.getArgument(0) + " OFFSET " + call.getArgument(1));
        lenient().when(this.paginationHelper.fetchPage(any(JdbcTemplate.class), anyString(), any(Object[].class),
                org.mockito.ArgumentMatchers.<RowMapper<JournalEntryData>>any())).thenAnswer(call -> {
                    final Object[] args = call.getArgument(2);
                    this.queries.add(new Query(call.getArgument(1), Arrays.asList(args), call.getArgument(3)));
                    return this.pages.isEmpty() ? new Page<>(List.of(), 0) : this.pages.remove(0);
                });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Nested
    class Filters {

        @Test
        void noFilterReadsEveryEntryInDateOrder() {
            final Query query = list(SearchParameters.builder().build());

            assertThat(query.conditions()).isEmpty();
            assertThat(query.args()).isEmpty();
            assertThat(query.order()).isEqualTo("order by journalEntry.entry_date, journalEntry.id");
        }

        @Test
        void allFiltersApplyTogetherWithTheirValuesInOrder() {
            final SearchParameters search = SearchParameters.builder().officeId(OFFICE_ID).hierarchy(".3.").currencyCode("UGX")
                    .createdByUserId(7L).loanId(11L).savingsId(12L).build();

            underTest.retrieveAll(search, 21L, null, JournalEntrySource.MANUAL, FROM, TO, FROM.plusDays(1), TO.plusDays(1), "TXN", 1, 9L,
                    null);

            final Query query = onlyQuery();
            assertThat(query.conditions()).isEqualTo("where journalEntry.transaction_id = ? and journalEntry.entity_type_enum = ?"
                    + " and journalEntry.office_id = ? and office.hierarchy like ? and journalEntry.currency_code = ?"
                    + " and journalEntry.created_by = ? and journalEntry.account_id = ? and journalEntry.department_id = ?"
                    + " and journalEntry.entry_date between ? and ? and journalEntry.submitted_on_date between ? and ?"
                    + " and journalEntry.manual_entry = ?"
                    + " and journalEntry.loan_transaction_id in (select id from m_loan_transaction where loan_id = ?)"
                    + " and journalEntry.savings_transaction_id in (select id from m_savings_account_transaction where savings_account_id = ?)");
            assertThat(query.args()).containsExactly("TXN", 1, OFFICE_ID, ".3.%", "UGX", 7L, 21L, 9L, FROM, TO, FROM.plusDays(1),
                    TO.plusDays(1), true, 11L, 12L);
        }

        @Test
        void zeroIdsDoNotFilter() {
            underTest.retrieveAll(SearchParameters.builder().officeId(0L).build(), 0L, null, null, null, null, null, null, " ", 0, 0L,
                    null);

            assertThat(onlyQuery().conditions()).isEmpty();
        }

        @Test
        void theVersionWithoutDepartmentDoesNotFilterOnIt() {
            underTest.retrieveAll(SearchParameters.builder().build(), 21L, null, null, null, null, null, null, null, null, null);

            assertThat(onlyQuery().conditions()).isEqualTo("where journalEntry.account_id = ?");
        }

        @Test
        void entryDateCanBeOpenAtEitherEnd() {
            byDates(FROM, null, null, null);
            byDates(null, TO, null, null);

            assertThat(queries.get(0).conditions()).isEqualTo("where journalEntry.entry_date >= ?");
            assertThat(queries.get(0).args()).containsExactly(FROM);
            assertThat(queries.get(1).conditions()).isEqualTo("where journalEntry.entry_date <= ?");
            assertThat(queries.get(1).args()).containsExactly(TO);
        }

        @Test
        void submittedOnDateCanBeOpenAtEitherEnd() {
            byDates(null, null, FROM, null);
            byDates(null, null, null, TO);

            assertThat(queries.get(0).conditions()).isEqualTo("where journalEntry.submitted_on_date >= ?");
            assertThat(queries.get(0).args()).containsExactly(FROM);
            assertThat(queries.get(1).conditions()).isEqualTo("where journalEntry.submitted_on_date <= ?");
            assertThat(queries.get(1).args()).containsExactly(TO);
        }

        @Test
        void submittedOnDateDoesNotDependOnTheEntryDate() {
            byDates(FROM, null, null, TO);
            byDates(null, TO, FROM, null);

            assertThat(queries.get(0).conditions()).isEqualTo("where journalEntry.entry_date >= ? and journalEntry.submitted_on_date <= ?");
            assertThat(queries.get(0).args()).containsExactly(FROM, TO);
            assertThat(queries.get(1).conditions()).isEqualTo("where journalEntry.entry_date <= ? and journalEntry.submitted_on_date >= ?");
            assertThat(queries.get(1).args()).containsExactly(TO, FROM);
        }

        @Test
        void onlyManualEntriesLeavesOutTheEntityTypeFilter() {
            underTest.retrieveAll(SearchParameters.builder().build(), null, true, null, null, null, null, null, null, 1, null, null);

            assertThat(onlyQuery().conditions()).isEqualTo("where journalEntry.manual_entry = ?");
            assertThat(onlyQuery().args()).containsExactly(true);
        }

        @Test
        void onlyManualEntriesFalseDoesNotFilter() {
            underTest.retrieveAll(SearchParameters.builder().build(), null, false, null, null, null, null, null, null, null, null, null);

            assertThat(onlyQuery().conditions()).isEmpty();
        }

        @Test
        void systemSourceKeepsOnlyEntriesThatAreNotManual() {
            underTest.retrieveAll(SearchParameters.builder().build(), null, null, JournalEntrySource.SYSTEM, null, null, null, null, null,
                    null, null, null);

            assertThat(onlyQuery().conditions()).isEqualTo("where journalEntry.manual_entry = ?");
            assertThat(onlyQuery().args()).containsExactly(false);
        }
    }

    @Nested
    class OrderAndPaging {

        @Test
        void sameDayEntriesKeepTheirOrderInTheChosenDirection() {
            final Query query = list(SearchParameters.builder().orderBy("journalEntry.entry_date").sortOrder("DESC").build());

            assertThat(query.order()).isEqualTo("order by journalEntry.entry_date DESC, journalEntry.id DESC");
        }

        @Test
        void sameDayEntriesKeepTheirOrderWithoutADirection() {
            final Query query = list(SearchParameters.builder().orderBy("journalEntry.entry_date").build());

            assertThat(query.order()).isEqualTo("order by journalEntry.entry_date, journalEntry.id");
        }

        @ParameterizedTest
        @ValueSource(strings = { "journalEntry.id", "id", "id,amount", "amount,id", "amount,id,officeId" })
        void anOrderThatAlreadyHasTheIdIsNotExtended(final String orderBy) {
            final Query query = list(SearchParameters.builder().orderBy(orderBy).build());

            assertThat(query.order()).isEqualTo("order by " + orderBy);
        }

        @Test
        void aRejectedOrderColumnStopsTheQuery() {
            doThrow(new PlatformApiDataValidationException("error.msg.invalid.table.column", "Invalid", "column")).when(columnValidator)
                    .validateSqlInjection(anyString(), any(String[].class));

            assertThatThrownBy(() -> list(SearchParameters.builder().orderBy("journalEntry.nothing").build()))
                    .isInstanceOf(PlatformApiDataValidationException.class);
            verifyNoInteractions(paginationHelper);
        }

        @Test
        void aSortDirectionOtherThanAscOrDescIsRefused() {
            assertThatThrownBy(() -> list(SearchParameters.builder().orderBy("journalEntry.id").sortOrder("DESC, (select 1)").build()))
                    .isInstanceOf(RuntimeException.class);
            verifyNoInteractions(paginationHelper);
        }

        @Test
        void aPageHasALimitAndAnOffset() {
            assertThat(list(SearchParameters.builder().limit(20).offset(40).build()).sql()).endsWith(" LIMIT 20 OFFSET 40");
        }

        @Test
        void aLimitWithoutAnOffsetStartsAtTheFirstRow() {
            assertThat(list(SearchParameters.builder().limit(20).build()).sql()).endsWith(" LIMIT 20");
        }
    }

    @Nested
    class Rows {

        @Test
        void mapsAManualEntry() throws Exception {
            final Map<String, Object> row = row();
            row.put("departmentId", 9L);
            row.put("departmentName", "Credit");
            row.put("externalAssetOwner", "owner-1");

            final JournalEntryData data = map(row, null);

            assertThat(data.getId()).isEqualTo(500L);
            assertThat(data.getOfficeId()).isEqualTo(OFFICE_ID);
            assertThat(data.getOfficeName()).isEqualTo("Branch");
            assertThat(data.getGlAccountId()).isEqualTo(21L);
            assertThat(data.getGlAccountName()).isEqualTo("Cash");
            assertThat(data.getGlAccountCode()).isEqualTo("1001");
            assertThat(data.getGlAccountType().getId()).isEqualTo(1L);
            assertThat(data.getTransactionDate()).isEqualTo(FROM);
            assertThat(data.getSubmittedOnDate()).isEqualTo(TO);
            assertThat(data.getCreatedDate()).isNotNull();
            assertThat(data.getEntryType().getId()).isEqualTo(2L);
            assertThat(data.getAmount()).isEqualByComparingTo("150");
            assertThat(data.getCurrency().getCode()).isEqualTo("UGX");
            assertThat(data.getManualEntry()).isTrue();
            assertThat(data.getReversed()).isFalse();
            assertThat(data.getEntityType()).isNull();
            assertThat(data.getEntityId()).isNull();
            assertThat(data.getCreatedByUserName()).isEqualTo("maker");
            assertThat(data.getComments()).isEqualTo("line");
            assertThat(data.getTransactionComments()).isEqualTo("memo");
            assertThat(data.getReferenceNumber()).isEqualTo("REF");
            assertThat(data.getDepartmentId()).isEqualTo(9L);
            assertThat(data.getDepartmentName()).isEqualTo("Credit");
            assertThat(data.getExternalAssetOwner()).isEqualTo("owner-1");
            assertThat(data.getTransactionDetails()).isNull();
            assertThat(data.getRunningBalanceComputed()).isNull();
        }

        @Test
        void readsRunningBalancesOnlyWhenAsked() throws Exception {
            final Map<String, Object> row = row();
            row.put("officeRunningBalance", new BigDecimal("10"));
            row.put("organizationRunningBalance", new BigDecimal("20"));
            row.put("runningBalanceComputed", true);

            final JournalEntryData data = map(row, new JournalEntryAssociationParametersData(false, true));

            assertThat(data.getOfficeRunningBalance()).isEqualByComparingTo("10");
            assertThat(data.getOrganizationRunningBalance()).isEqualByComparingTo("20");
            assertThat(data.getRunningBalanceComputed()).isTrue();
        }

        @Test
        void mapsTheLoanTransactionWithItsPaymentAndNote() throws Exception {
            final Map<String, Object> row = row();
            row.put("transactionId", "L77");
            row.put("entityType", 1);
            row.put("entityId", 8L);
            row.put("loanTransactionType", 2);
            row.put("paymentTypeId", 4L);
            row.put("paymentTypeName", "Mobile money");
            row.put("receiptNumber", "R1");
            row.put("noteId", 6L);
            row.put("transactionNote", "paid at the counter");

            final JournalEntryData data = map(row, new JournalEntryAssociationParametersData(true, false));

            assertThat(data.getEntityId()).isEqualTo(8L);
            assertThat(data.getTransactionDetails().getTransactionId()).isEqualTo(77L);
            assertThat(data.getTransactionDetails().getTransactionType().getCode()).isEqualTo("loanTransactionType.repayment");
            assertThat(data.getTransactionDetails().getPaymentDetails().getPaymentType().getName()).isEqualTo("Mobile money");
            assertThat(data.getTransactionDetails().getPaymentDetails().getReceiptNumber()).isEqualTo("R1");
            assertThat(data.getTransactionDetails().getNoteData().getNote()).isEqualTo("paid at the counter");
        }

        @Test
        void mapsTheSavingsTransactionWithoutPaymentOrNote() throws Exception {
            final Map<String, Object> row = row();
            row.put("transactionId", "S78");
            row.put("entityType", 2);
            row.put("savingsTransactionType", 1);

            final JournalEntryData data = map(row, new JournalEntryAssociationParametersData(true, false));

            assertThat(data.getTransactionDetails().getTransactionId()).isEqualTo(78L);
            assertThat(data.getTransactionDetails().getTransactionType().getCode()).isEqualTo("savingsAccountTransactionType.deposit");
            assertThat(data.getTransactionDetails().getPaymentDetails()).isNull();
            assertThat(data.getTransactionDetails().getNoteData()).isNull();
        }

        @Test
        void anotherProductHasNoTransactionType() throws Exception {
            final Map<String, Object> row = row();
            row.put("transactionId", "none");
            row.put("entityType", 5);

            final JournalEntryData data = map(row, new JournalEntryAssociationParametersData(true, false));

            assertThat(data.getEntityType()).isNotNull();
            assertThat(data.getTransactionDetails().getTransactionId()).isNull();
            assertThat(data.getTransactionDetails().getTransactionType()).isNull();
        }

        /** Maps one row and checks that the query selects every column that the mapper reads. */
        private JournalEntryData map(final Map<String, Object> row, final JournalEntryAssociationParametersData parameters)
                throws Exception {
            underTest.retrieveAll(SearchParameters.builder().build(), null, null, null, null, null, null, null, null, null, null,
                    parameters);
            final RowStub stub = new RowStub(row);
            final JournalEntryData data = onlyQuery().mapper().mapRow(stub.resultSet(), 0);
            assertThat(stub.columnsMissingFrom(onlyQuery().sql())).isEmpty();
            return data;
        }
    }

    @Nested
    class SingleEntry {

        @Test
        void readsTheEntryWithoutAnOfficeRestriction() {
            final JournalEntryData entry = new JournalEntryData();
            when(jdbcTemplate.queryForObject(anyString(), anyMapper(), eq(500L))).thenReturn(entry);

            assertThat(underTest.retrieveGLJournalEntryById(500L, null, " ")).isSameAs(entry);
        }

        @Test
        void readsTheEntryOnlyInsideTheUsersOffices() {
            final JournalEntryData entry = new JournalEntryData();
            when(jdbcTemplate.queryForObject(org.mockito.ArgumentMatchers.endsWith("journalEntry.id = ? and office.hierarchy like ?"),
                    anyMapper(), eq(500L), eq(".3.%"))).thenReturn(entry);

            assertThat(underTest.retrieveGLJournalEntryById(500L, new JournalEntryAssociationParametersData(), ".3.")).isSameAs(entry);
        }

        @Test
        void anUnknownEntryIsNotFound() {
            when(jdbcTemplate.queryForObject(anyString(), anyMapper(), eq(500L))).thenThrow(new EmptyResultDataAccessException(1));

            assertThatThrownBy(() -> underTest.retrieveGLJournalEntryById(500L, null, null))
                    .isInstanceOf(JournalEntriesNotFoundException.class);
        }

        private RowMapper<JournalEntryData> anyMapper() {
            return any();
        }
    }

    @Nested
    class ByEntity {

        @Test
        void readsTheEntriesOfOneTransaction() {
            underTest.retrieveJournalEntriesByEntityId("L77", 8L, 1);

            assertThat(onlyQuery().conditions()).isEqualTo(
                    "where journalEntry.transaction_id = ? and journalEntry.entity_id = ? and journalEntry.entity_type_enum = ?");
            assertThat(onlyQuery().args()).containsExactly("L77", 8L, 1);
            assertThat(onlyQuery().sql()).contains("officeRunningBalance", "transactionNote");
        }

        @ParameterizedTest
        @CsvSource({ ",8,1", "L77,,1", "L77,8," })
        void aMissingFilterFindsNothing(final String transactionId, final Long entityId, final Integer entityType) {
            assertThat(underTest.retrieveJournalEntriesByEntityId(transactionId, entityId, entityType).getPageItems()).isEmpty();
            verifyNoInteractions(paginationHelper);
        }
    }

    @Nested
    class OpeningBalances {

        @Test
        void groupsEveryAccountExceptTheContraAccountByType() {
            contraAccount(CONTRA_ID, GLAccountType.EQUITY);
            accounts(account(1L, GLAccountType.ASSET), account(2L, GLAccountType.LIABILITY), account(3L, GLAccountType.EQUITY),
                    account(4L, GLAccountType.INCOME), account(5L, GLAccountType.EXPENSE), account(CONTRA_ID, GLAccountType.EQUITY));

            final OfficeOpeningBalancesData data = underTest.retrieveOfficeOpeningBalances(OFFICE_ID, "UGX");

            assertThat(data).extracting("officeId", "officeName", "transactionDate").containsExactly(OFFICE_ID, "Branch", TODAY);
            assertThat(accountsIn(data, "assetAccountOpeningBalances")).containsExactly(1L);
            assertThat(accountsIn(data, "liabityAccountOpeningBalances")).containsExactly(2L);
            assertThat(accountsIn(data, "equityAccountOpeningBalances")).containsExactly(3L);
            assertThat(accountsIn(data, "incomeAccountOpeningBalances")).containsExactly(4L);
            assertThat(accountsIn(data, "expenseAccountOpeningBalances")).containsExactly(5L);
        }

        @Test
        void showsTheAmountsOfTheLatestOpeningBalance() {
            contraAccount(CONTRA_ID, GLAccountType.EQUITY);
            accounts(account(1L, GLAccountType.ASSET), account(2L, GLAccountType.ASSET));
            final JournalEntryData old = entry(CONTRA_ID, "OLD", null);
            final JournalEntryData latest = entry(CONTRA_ID, "LATEST", null);
            final JournalEntryData cash = entry(1L, "LATEST", BigDecimal.TEN);
            pages.add(new Page<>(List.of(old, latest), 2));
            pages.add(new Page<>(List.of(cash), 1));

            final OfficeOpeningBalancesData data = underTest.retrieveOfficeOpeningBalances(OFFICE_ID, "UGX");

            assertThat(queries.get(0).args()).containsExactly(OFFICE_ID, "UGX", CONTRA_ID);
            assertThat(queries.get(1).args()).containsExactly("LATEST", OFFICE_ID, "UGX");
            assertThat(entriesIn(data, "assetAccountOpeningBalances")).extracting(JournalEntryData::getAmount)
                    .containsExactly(BigDecimal.TEN, null);
        }

        @Test
        void needsAContraAccount() {
            when(financialActivityAccountRepositoryWrapper.findByFinancialActivityTypeWithNotFoundDetection(300))
                    .thenReturn(FinancialActivityAccount.createNew(new GLAccount(), 300));

            assertThatThrownBy(() -> underTest.retrieveOfficeOpeningBalances(OFFICE_ID, "UGX"))
                    .isInstanceOf(GeneralPlatformDomainRuleException.class).hasFieldOrPropertyWithValue("globalisationMessageCode",
                            "error.msg.financial.activity.mapping.opening.balance.contra.account.cannot.be.null");
        }

        @Test
        void theContraAccountMustBeAnEquityAccount() {
            contraAccount(CONTRA_ID, GLAccountType.ASSET);

            assertThatThrownBy(() -> underTest.retrieveOfficeOpeningBalances(OFFICE_ID, "UGX"))
                    .isInstanceOf(GeneralPlatformDomainRuleException.class).hasFieldOrPropertyWithValue("globalisationMessageCode",
                            "error.msg.configuration.opening.balance.contra.account.value.is.invalid.account.type");
        }

        private void contraAccount(final Long id, final GLAccountType type) {
            final GLAccount contra = new GLAccount();
            ReflectionTestUtils.setField(contra, "id", id);
            when(financialActivityAccountRepositoryWrapper.findByFinancialActivityTypeWithNotFoundDetection(300))
                    .thenReturn(FinancialActivityAccount.createNew(contra, 300));
            when(glAccountReadPlatformService.retrieveGLAccountById(eq(id), any())).thenReturn(account(id, type));
        }

        private void accounts(final GLAccountData... accounts) {
            final OfficeData office = mock(OfficeData.class);
            when(office.getName()).thenReturn("Branch");
            when(officeReadPlatformService.retrieveOffice(OFFICE_ID)).thenReturn(office);
            when(glAccountReadPlatformService.retrieveAllEnabledDetailGLAccounts()).thenReturn(List.of(accounts));
        }

        private GLAccountData account(final Long id, final GLAccountType type) {
            return new GLAccountData().setId(id).setName("Account " + id).setType(AccountingEnumerations.gLAccountType(type));
        }

        private JournalEntryData entry(final Long accountId, final String transactionId, final BigDecimal amount) {
            final JournalEntryData entry = JournalEntryData.fromGLAccountData(account(accountId, GLAccountType.ASSET));
            entry.setTransactionId(transactionId);
            entry.setAmount(amount);
            return entry;
        }

        @SuppressWarnings("unchecked")
        private List<JournalEntryData> entriesIn(final OfficeOpeningBalancesData data, final String group) {
            return (List<JournalEntryData>) ReflectionTestUtils.getField(data, group);
        }

        private List<Long> accountsIn(final OfficeOpeningBalancesData data, final String group) {
            return entriesIn(data, group).stream().map(JournalEntryData::getGlAccountId).toList();
        }
    }

    private Query list(final SearchParameters search) {
        this.underTest.retrieveAll(search, null, null, null, null, null, null, null, null, null, null, null);
        return onlyQuery();
    }

    private void byDates(final LocalDate from, final LocalDate to, final LocalDate submittedFrom, final LocalDate submittedTo) {
        this.underTest.retrieveAll(SearchParameters.builder().build(), null, null, null, from, to, submittedFrom, submittedTo, null, null,
                null, null);
    }

    private Query onlyQuery() {
        assertThat(this.queries).hasSize(1);
        return this.queries.get(0);
    }

    private static Map<String, Object> row() {
        final Map<String, Object> row = new HashMap<>();
        row.put("id", 500L);
        row.put("officeId", OFFICE_ID);
        row.put("officeName", "Branch");
        row.put("glAccountId", 21L);
        row.put("glAccountName", "Cash");
        row.put("glAccountCode", "1001");
        row.put("classification", 1);
        row.put("transactionDate", Date.valueOf(FROM));
        row.put("submittedOnDate", Date.valueOf(TO));
        row.put("createdDate", Timestamp.valueOf("2026-07-31 10:00:00"));
        row.put("manualEntry", true);
        row.put("amount", new BigDecimal("150"));
        row.put("entryType", 2);
        row.put("transactionId", "TXN");
        row.put("createdByUserId", 7L);
        row.put("createdByUserName", "maker");
        row.put("comments", "line");
        row.put("transactionComments", "memo");
        row.put("referenceNumber", "REF");
        row.put("currencyCode", "UGX");
        row.put("currencyName", "Uganda Shilling");
        row.put("currencyDigits", 0);
        return row;
    }
}
