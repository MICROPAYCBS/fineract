/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.savings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.common.AccountingRuleType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartReadService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositProductData;
import org.apache.fineract.portfolio.savings.data.FixedDepositProductData;
import org.apache.fineract.portfolio.savings.data.RecurringDepositProductData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountData;
import org.apache.fineract.portfolio.savings.data.SavingsProductData;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.apache.fineract.portfolio.savings.exception.FixedDepositProductNotFoundException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountNotFoundException;
import org.apache.fineract.portfolio.savings.exception.SavingsProductNotFoundException;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingReadService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTransactionReadService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * Reading savings accounts and savings, fixed and recurring deposit products: which rows a query asks for, and that
 * each row mapper reads only columns its query selects.
 */
class MicropaySavingsReadServicesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final String STILL_OPEN = "(sp.close_date is null or sp.close_date >= TODAY)";

    private final ServiceMocks mocks = new ServiceMocks();
    private final Map<String, Object> row = new HashMap<>();
    private final List<Object> parameters = new ArrayList<>();
    private String sql;
    private boolean noRows;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        this.mocks.use(JdbcTemplate.class, mock(JdbcTemplate.class, this::query));
        final DatabaseSpecificSQLGenerator generator = mock(DatabaseSpecificSQLGenerator.class);
        when(generator.currentBusinessDate()).thenReturn("TODAY");
        when(generator.calcFoundRows()).thenReturn("");
        when(generator.limit(anyInt())).thenAnswer(call -> "LIMIT " + call.getArgument(0));
        when(generator.limit(anyInt(), anyInt())).thenAnswer(call -> "LIMIT " + call.getArgument(0) + " OFFSET " + call.getArgument(1));
        when(generator.dateDiff(anyString(), anyString()))
                .thenAnswer(call -> "DIFF(" + call.getArgument(0) + ", " + call.getArgument(1) + ")");
        this.mocks.use(DatabaseSpecificSQLGenerator.class, generator);
        this.row.putAll(Map.of("id", 3L, "name", "Gold", "currencyCode", "UGX", "currencyDigits", 0, "accountingType", 2,
                "nominalAnnualInterestRate", new BigDecimal("4.5"), "interestPostingPeriodType", 4, "interestCalculationType", 1,
                "interestCalculationDaysInYearType", 365));
        this.row.putAll(Map.of("compoundingInterestPeriodType", 1, "interestCompoundingPeriodType", 1, "lockinPeriodFrequency", 6,
                "lockinPeriodFrequencyType", 2, "taxGroupId", 9L, "taxGroupName", "WHT", "startDate", Date.valueOf(TODAY.minusYears(1))));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    /** Stands in for the database: keeps the query and its parameters, and answers with the one row. */
    private Object query(final InvocationOnMock call) throws Exception {
        final String method = call.getMethod().getName();
        if (!method.startsWith("query")) {
            return null;
        }
        this.sql = call.getArgument(0);
        this.parameters.clear();
        Object answer = 3L;
        for (final Object argument : Arrays.asList(call.getArguments()).subList(1, call.getArguments().length)) {
            if (argument instanceof RowMapper<?> mapper) {
                answer = map(mapper, this.sql);
            } else if (argument instanceof Class<?> type) {
                answer = type == Integer.class ? 1 : type == String.class ? "000003" : 3L;
            } else if (argument instanceof Object[] array) {
                this.parameters.addAll(Arrays.asList(array));
            } else {
                this.parameters.add(argument);
            }
        }
        if (this.noRows) {
            if ("queryForObject".equals(method)) {
                throw new EmptyResultDataAccessException(1);
            }
            return List.of();
        }
        return "queryForObject".equals(method) ? answer : List.of(answer);
    }

    private Object map(final RowMapper<?> mapper, final String query) throws Exception {
        final RowStub stub = new RowStub(this.row);
        final Object mapped = mapper.mapRow(stub.resultSet(), 0);
        assertThat(stub.columnsMissingFrom(query)).as("columns read but not selected").isEmpty();
        return mapped;
    }

    // ---- savings products

    private MicropaySavingsProductReadPlatformServiceImpl savingsProducts() {
        final var service = this.mocks.build(MicropaySavingsProductReadPlatformServiceImpl.class);
        when(this.mocks.get(FineractEntityAccessUtil.class).filterVisibleToOffice_ifGlobalConfigEnabled(any(), any(), any(), any()))
                .thenAnswer(call -> call.getArgument(2));
        return service;
    }

    @Test
    void aSavingsProductIsReadWithItsRulesAndDates() {
        this.row.putAll(Map.of("allowOverdraft", true, "overdraftLimit", new BigDecimal("500"), "isDormancyTrackingActive", true,
                "daysToInactive", 90L, "daysToDormancy", 180L, "daysToEscheat", 720L));

        final SavingsProductData product = savingsProducts().retrieveOne(3L);

        assertThat(this.sql).contains("sp.id = ? and sp.deposit_type_enum = ?");
        assertThat(this.parameters).containsExactly(3L, 100);
        assertThat(product.getName()).isEqualTo("Gold");
        assertThat(product.getStartDate()).isEqualTo(TODAY.minusYears(1));
        assertThat(product.getCloseDate()).isNull();
        assertThat(product.getStatus()).isEqualTo("savingsProduct.active");
        assertThat(product).hasFieldOrPropertyWithValue("allowOverdraft", true).hasFieldOrPropertyWithValue("daysToInactive", 90L)
                .hasFieldOrPropertyWithValue("overdraftLimit", new BigDecimal("500"));
    }

    @Test
    void aProductIsInactiveFromTheDayAfterItsCloseDate() {
        this.row.put("closeDate", Date.valueOf(TODAY));
        assertThat(savingsProducts().retrieveOne(3L).getStatus()).isEqualTo("savingsProduct.active");

        this.row.put("closeDate", Date.valueOf(TODAY.minusDays(1)));
        assertThat(savingsProducts().retrieveOne(3L).getStatus()).isEqualTo("savingsProduct.inActive");
        assertThat(depositProducts().retrieveOne(DepositAccountType.FIXED_DEPOSIT, 3L)).hasFieldOrPropertyWithValue("status",
                "savingsProduct.inActive");
    }

    @Test
    void aSavingsProductThatDoesNotExistIsNotFound() {
        this.noRows = true;

        assertThatThrownBy(() -> savingsProducts().retrieveOne(3L)).isInstanceOf(SavingsProductNotFoundException.class);
    }

    @Test
    void choicesLeaveOutClosedProductsAndTheFullListDoesNot() {
        final var service = savingsProducts();

        assertThat(service.retrieveAll()).hasSize(1);
        assertThat(this.sql).doesNotContain("close_date is null");
        assertThat(service.retrieveAllForLookup()).hasSize(1);
        assertThat(this.sql).contains(STILL_OPEN);
        assertThat(service.retrieveAllForLookupByType(null)).hasSize(1);
        assertThat(this.sql).contains(STILL_OPEN);
        assertThat(service.retrieveAllForLookupByType(true)).hasSize(1);
        assertThat(this.sql).contains(STILL_OPEN).contains("sp.allow_overdraft=?");
        assertThat(this.parameters).containsExactly(true, 100);
        assertThat(service.retrieveAllForCurrency("UGX")).hasSize(1);
        assertThat(this.parameters).containsExactly("UGX");
    }

    @Test
    void productsNotOpenToTheOfficeAreLeftOut() {
        final var service = savingsProducts();
        when(this.mocks.get(FineractEntityAccessUtil.class).filterVisibleToOffice_ifGlobalConfigEnabled(any(), any(), any(), any()))
                .thenReturn(List.of());

        assertThat(List.<Collection<SavingsProductData>>of(service.retrieveAll(), service.retrieveAllForLookup(),
                service.retrieveAllForLookupByType(null), service.retrieveAllForLookupByType(false), service.retrieveAllForCurrency("UGX")))
                .allSatisfy(products -> assertThat(products).isEmpty());
    }

    // ---- fixed and recurring deposit products

    private MicropayDepositProductReadPlatformServiceImpl depositProducts() {
        return this.mocks.build(MicropayDepositProductReadPlatformServiceImpl.class);
    }

    @Test
    void depositProductsAreReadWithTheirTerms() {
        this.row.putAll(Map.of("preClosurePenalInterestOnId", 1, "minDepositTerm", 3, "maxDepositTerm", 12, "minDepositTermTypeId", 2,
                "maxDepositTermTypeId", 2, "inMultiplesOfDepositTermTypeId", 2, "depositAmount", new BigDecimal("1000"),
                "isMandatoryDeposit", true));

        final DepositProductData fixed = depositProducts().retrieveOne(DepositAccountType.FIXED_DEPOSIT, 3L);
        assertThat(this.parameters).containsExactly(3L, 200);
        assertThat(fixed).isInstanceOf(FixedDepositProductData.class).hasFieldOrPropertyWithValue("minDepositTerm", 3)
                .hasFieldOrPropertyWithValue("depositAmount", new BigDecimal("1000"));

        final DepositProductData recurring = depositProducts().retrieveOne(DepositAccountType.RECURRING_DEPOSIT, 3L);
        assertThat(this.parameters).containsExactly(3L, 300);
        assertThat(recurring).isInstanceOf(RecurringDepositProductData.class).hasFieldOrPropertyWithValue("isMandatoryDeposit", true)
                .hasFieldOrPropertyWithValue("maxDepositTerm", 12);
    }

    @Test
    void aDepositProductComesWithItsInterestCharts() {
        final var service = depositProducts();

        assertThat(service.retrieveOneWithChartSlabs(DepositAccountType.FIXED_DEPOSIT, 3L)).hasFieldOrPropertyWithValue("name", "Gold");
        assertThat(service.retrieveOneWithChartSlabs(DepositAccountType.RECURRING_DEPOSIT, 3L)).hasFieldOrPropertyWithValue("name", "Gold");

        verify(this.mocks.get(InterestRateChartReadService.class), times(2)).retrieveAllWithSlabsWithTemplate(3L);
    }

    @Test
    void depositProductChoicesLeaveOutClosedProducts() {
        final var service = depositProducts();

        assertThat(service.retrieveAll(DepositAccountType.FIXED_DEPOSIT)).hasSize(1);
        assertThat(this.sql).doesNotContain("close_date is null");
        assertThat(service.retrieveAllForLookup(DepositAccountType.RECURRING_DEPOSIT)).hasSize(1);
        assertThat(this.sql).contains(STILL_OPEN);
        assertThat(this.parameters).containsExactly(300);
    }

    @Test
    void aMissingOrUnknownKindOfDepositProductIsNotReturned() {
        assertThat(depositProducts().retrieveAll(DepositAccountType.SAVINGS_DEPOSIT)).isNull();
        assertThat(depositProducts().retrieveOne(DepositAccountType.SAVINGS_DEPOSIT, 3L)).isNull();

        this.noRows = true;
        assertThatThrownBy(() -> depositProducts().retrieveOne(DepositAccountType.FIXED_DEPOSIT, 3L))
                .isInstanceOf(FixedDepositProductNotFoundException.class);
    }

    // ---- savings accounts

    private MicropaySavingsAccountReadPlatformServiceImpl accounts(final boolean crossBranch) {
        this.row.putAll(Map.of("accountNo", "000003", "depositType", 100, "statusEnum", 300, "subStatusEnum", 0, "clientId", 4L,
                "productId", 5L, "accountBalance", new BigDecimal("750")));
        final var service = this.mocks.build(MicropaySavingsAccountReadPlatformServiceImpl.class);
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".5.");
        final AppUser user = mock(AppUser.class);
        when(user.getOffice()).thenReturn(office);
        when(this.mocks.get(PlatformSecurityContext.class).authenticatedUser()).thenReturn(user);
        when(this.mocks.get(PlatformSecurityContext.class).officeHierarchy()).thenReturn(".5.");
        when(this.mocks.get(org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService.class)
                .isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(crossBranch);
        return service;
    }

    @Test
    void anAccountIsReadOnlyWithinTheUsersBranches() {
        final SavingsAccountData account = accounts(false).retrieveOne(3L);

        assertThat(this.sql).contains("sa.id = ? and (o.id is null or o.hierarchy like ?)");
        assertThat(this.parameters).containsExactly(3L, ".5.%");
        assertThat(account.getAccountNo()).isEqualTo("000003");
        assertThat(account.getSummary().getAccountBalance()).isEqualByComparingTo("750");
    }

    @Test
    void crossBranchAccessWidensTheBranchLimitOnly() {
        accounts(true).retrieveOne(3L);
        assertThat(this.sql).contains("sa.id = ? and (o.id is null or o.hierarchy like ? or 1=1)");

        assertThat(page(true, SearchParameters.builder().status("300").build()))
                .contains("(o.hierarchy like ? or 1=1) and sa.status_enum = ?");
    }

    @Test
    void anAccountOutsideTheBranchIsNotFound() {
        this.noRows = true;

        assertThatThrownBy(() -> accounts(false).retrieveOne(3L)).isInstanceOf(SavingsAccountNotFoundException.class);
        assertThatThrownBy(() -> accounts(false).retrieveAccountNumberByAccountId(3L)).isInstanceOf(SavingsAccountNotFoundException.class);
    }

    private String page(final boolean crossBranch, final SearchParameters search) {
        accounts(crossBranch).retrieveAll(search);
        final ArgumentCaptor<String> query = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(this.mocks.get(PaginationHelper.class), atLeastOnce()).fetchPage(any(), query.capture(), arguments.capture(), any());
        this.parameters.clear();
        this.parameters.addAll(Arrays.asList(arguments.getValue()));
        return query.getValue();
    }

    @Test
    void theListIsFilteredSortedAndPaged() {
        final String all = page(false, SearchParameters.builder().status("300").externalId("x-1").officeId(6L).orderBy("sa.id")
                .sortOrder("desc").limit(10).offset(20).build());

        assertThat(all).contains("(o.hierarchy like ?)").contains("sa.external_id = ?").contains("c.office_id = ?")
                .endsWith("order by sa.id desc LIMIT 10 OFFSET 20");
        assertThat(this.parameters).containsExactly(".5.%", 300, "x-1", 6L);
        verify(this.mocks.get(ColumnValidator.class)).validateSqlInjection(any(), eq("sa.id"));
        verify(this.mocks.get(ColumnValidator.class)).validateSqlInjection(any(), eq("desc"));

        assertThat(page(false, SearchParameters.builder().limit(10).build())).endsWith("LIMIT 10");
        assertThat(page(false, null)).endsWith("(o.hierarchy like ?)");
    }

    @Test
    void theActiveAccountsOfAClientCanBeNarrowedDown() {
        final var service = accounts(false);

        assertThat(service.retrieveAllForLookup(4L)).hasSize(1);
        assertThat(this.parameters).containsExactly(4L);
        assertThat(service.retrieveActiveForLookup(4L, DepositAccountType.SAVINGS_DEPOSIT)).hasSize(1);
        assertThat(this.parameters).containsExactly(4L, 100);
        assertThat(service.retrieveActiveForLookup(4L, DepositAccountType.SAVINGS_DEPOSIT, "UGX")).hasSize(1);
        assertThat(this.sql).contains("sa.status_enum = 300").contains("sa.currency_code = ?");
        assertThat(this.parameters).containsExactly(4L, 100, "UGX");
        assertThat(service.retrieveForLookup(4L, null)).hasSize(1);
        assertThat(this.parameters).containsExactly(4L);
        assertThat(service.retrieveForLookup(4L, true)).hasSize(1);
        assertThat(this.sql).contains("sa.allow_overdraft = ?");
        assertThat(this.parameters).containsExactly(4L, true);
        assertThat(service.isAccountBelongsToClient(4L, 3L, DepositAccountType.SAVINGS_DEPOSIT, "UGX")).isTrue();
        assertThat(this.parameters).containsExactly(3L, 4L, 100, "UGX");
        assertThat(service.retrieveAccountNumberByAccountId(3L)).isEqualTo("000003");
        assertThat(service.getAccountsIdsByStatusPaged(300, 50, 7L)).containsExactly(3L);
        assertThat(this.parameters).containsExactly(7L, 300, 50);
    }

    @Test
    void dormancyCountsFromTheLastMovementOfTheCustomerOrTheGl() {
        final var service = accounts(false);

        assertThat(service.retrieveSavingsIdsPendingInactive(TODAY)).containsExactly(3L);
        assertDormancy(0, "days_to_inactive");
        assertThat(service.retrieveSavingsIdsPendingDormant(TODAY)).containsExactly(3L);
        assertDormancy(100, "days_to_dormancy");
        assertThat(service.retrieveSavingsIdsPendingEscheat(TODAY)).containsExactly(3L);
        assertDormancy(200, "days_to_escheat");
    }

    private void assertDormancy(final int subStatus, final String days) {
        assertThat(this.sql).contains("sa.sub_status_enum = " + subStatus).contains(">= sp." + days)
                .contains("sat.transaction_type_enum in (1,2,22,23)").contains("sat.is_reversed = false and sat.is_reversal = false")
                .contains("sp.is_dormancy_tracking_active = true").containsIgnoringCase("activatedon_date");
        assertThat(this.parameters).containsExactly(TODAY);
    }

    @Test
    void theRestIsAskedOfTheServicesThatKnowIt() {
        final var service = accounts(false);
        final var transactions = this.mocks.get(SavingsAccountTransactionReadService.class);
        final var repository = this.mocks.get(SavingsAccountRepositoryWrapper.class);
        final ExternalId externalId = new ExternalId("x-1");
        when(repository.findIdByExternalId(externalId)).thenReturn(3L);
        when(transactions.retrieveSavingsTransactionIdByExternalId(externalId)).thenReturn(8L);

        assertThat(service.retrieveAccountIdByExternalId(externalId)).isEqualTo(3L);
        assertThat(service.retrieveSavingsTransactionIdByExternalId(externalId)).isEqualTo(8L);
        service.retrieveDepositTransactionTemplate(3L, DepositAccountType.SAVINGS_DEPOSIT);
        verify(transactions).retrieveDepositTransactionTemplate(3L, DepositAccountType.SAVINGS_DEPOSIT);
        service.retrieveAllTransactions(3L, DepositAccountType.SAVINGS_DEPOSIT);
        verify(transactions).retrieveAllTransactions(3L, DepositAccountType.SAVINGS_DEPOSIT);
        service.retrieveSavingsTransaction(3L, 8L, DepositAccountType.SAVINGS_DEPOSIT);
        verify(transactions).retrieveSavingsTransaction(3L, 8L, DepositAccountType.SAVINGS_DEPOSIT);
        service.retrieveAllTransactionData(List.of("ref"));
        verify(transactions).retrieveAllTransactionData(List.of("ref"));
        service.retrieveAllSavingsDataForInterestPosting(true, 50, 300, 7L);
        verify(this.mocks.get(SavingsAccountInterestPostingReadService.class)).retrieveAllSavingsDataForInterestPosting(true, 50, 300, 7L);

        final SavingsAccount account = mock(SavingsAccount.class);
        when(account.getId()).thenReturn(3L);
        service.retrievePeriodicAccrualData(TODAY, account);
        service.retrievePeriodicAccrualData(TODAY, null);
        final Integer active = SavingsAccountStatusType.ACTIVE.getValue();
        final Integer accrual = AccountingRuleType.ACCRUAL_PERIODIC.getValue();
        verify(repository).findAccrualData(TODAY, 3L, active, accrual);
        verify(repository).findAccrualData(TODAY, null, active, accrual);
    }
}
