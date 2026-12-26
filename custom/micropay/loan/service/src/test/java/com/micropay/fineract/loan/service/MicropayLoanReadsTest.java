/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.loan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.portfolio.calendar.data.CalendarData;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyRangeData;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.floatingrates.data.InterestRatePeriodData;
import org.apache.fineract.portfolio.floatingrates.service.FloatingRatesReadService;
import org.apache.fineract.portfolio.group.data.GroupGeneralData;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanAccountData;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.OverdueLoanScheduleData;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** The loan list and its filters, the lists that the nightly jobs work through, and the application templates. */
class MicropayLoanReadsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, 0);

    private final JdbcTemplate database = database();
    private final JdbcTemplate captured = mock(JdbcTemplate.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final Office office = mock(Office.class);
    private final LoanRepositoryWrapper loans = mock(LoanRepositoryWrapper.class);
    private final LoanProductReadPlatformService products = mock(LoanProductReadPlatformService.class);
    private final ClientReadPlatformService clients = mock(ClientReadPlatformService.class);
    private final GroupReadPlatformService groups = mock(GroupReadPlatformService.class);
    private final CalendarReadPlatformService calendars = mock(CalendarReadPlatformService.class);
    private final StaffReadService staff = mock(StaffReadService.class);
    private final FloatingRatesReadService floatingRates = mock(FloatingRatesReadService.class);
    private final ConfigurationDomainService configuration = mock(ConfigurationDomainService.class);
    private final DelinquencyReadPlatformService delinquency = mock(DelinquencyReadPlatformService.class);
    private final CrossBranchClientAccessReadService crossBranch = mock(CrossBranchClientAccessReadService.class);
    private final MicropayLoanReadPlatformServiceImpl list = service(this.captured);
    private final MicropayLoanReadPlatformServiceImpl reads = service(this.database);
    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        this.moneyHelper = Mockito.mockStatic(MoneyHelper.class);
        this.moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
        this.moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        final AppUser user = mock(AppUser.class);
        when(this.context.authenticatedUser()).thenReturn(user);
        when(user.getOffice()).thenReturn(this.office);
        when(this.office.getHierarchy()).thenReturn(".");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        this.moneyHelper.close();
    }

    // ---- the loan list

    @Test
    void headOfficeCountsLoansWithoutJoins() {
        final LoanAccountData loan = new LoanAccountData().setId(7L);
        final LoanAccountData unsaved = new LoanAccountData();
        rows(loan, unsaved);
        final DelinquencyRangeData range = mock(DelinquencyRangeData.class);
        when(this.delinquency.retrieveCurrentDelinquencyTags(List.of(7L))).thenReturn(Map.of(7L, range));
        assertThat(this.list.retrieveAll(null).getPageItems()).containsExactly(loan, unsaved);
        assertSame(range, loan.getDelinquencyRange());
        assertNull(unsaved.getDelinquencyRange());
        assertThat(query().sql).contains("(l.client_id is not null or l.group_id is not null)").endsWith("order by l.id");
        assertThat(query().args).isEmpty();
    }

    @Test
    void aBranchSeesItsOwnLoansAndThoseTransferredToIt() {
        when(this.office.getHierarchy()).thenReturn(".2.");
        rows();
        this.list.retrieveAll(null);
        assertThat(query().sql).contains("c.transfer_to_office_id in").doesNotContain("or 1=1");
        assertThat(query().args).containsExactly(".2.%", ".2.%", ".2.%");
        verify(this.delinquency, never()).retrieveCurrentDelinquencyTags(any());
        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);
        this.list.retrieveAll(null);
        assertThat(query().sql).contains("or 1=1)");
    }

    @Test
    void everyFilterIsUsedInTheListAndTheCount() {
        rows(new LoanAccountData().setId(1L));
        when(this.captured.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(41);
        final var page = this.list.retrieveAll(SearchParameters.builder().status("300").externalId("X").officeId(2L).accountNo("000")
                .clientId(20L).limit(1).offset(3).build());
        assertEquals(41, page.getTotalFilteredRecords());
        assertThat(query().args).containsExactly(300, "X", 2L, 2L, "000", 20L);
        assertThat(query().sql).contains("(c.office_id = ? or g.office_id = ?)", "page_ids join m_loan l");
        final ArgumentCaptor<String> count = ArgumentCaptor.forClass(String.class);
        verify(this.captured).queryForObject(count.capture(), eq(Integer.class), any(Object[].class));
        assertThat(count.getValue()).startsWith("select count(*) from m_loan l left join m_client c")
                .contains("(c.office_id = ? or g.office_id = ?)", "l.loan_status_id = ?");
    }

    @Test
    void sorting() {
        rows();
        this.list.retrieveAll(SearchParameters.builder().orderBy("accountNo").sortOrder("desc").limit(5).build());
        assertThat(query().sql).contains("page_ids", "order by l.account_no desc");
        this.list.retrieveAll(SearchParameters.builder().orderBy("id").limit(5).build());
        assertThat(query().sql).contains("order by l.id");
        this.list.retrieveAll(SearchParameters.builder().orderBy("clientName").limit(5).build());
        assertThat(query().sql).as("not a unique column, so the details are joined first").doesNotContain("page_ids")
                .contains("order by clientName");
        this.list.retrieveAll(SearchParameters.builder().build());
        assertThat(query().sql).contains("order by l.id");
    }

    @Test
    void oneLoanIsReadWithinTheUsersBranches() {
        when(this.office.getHierarchy()).thenReturn(".2.");
        final LoanAccountData loan = new LoanAccountData();
        doReturn(loan).when(this.captured).queryForObject(anyString(), any(RowMapper.class), any(Object[].class));
        assertSame(loan, this.list.retrieveOne(7L));
        assertSame(loan, this.list.retrieveLoanByLoanAccount("0007"));
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.captured, Mockito.times(2)).queryForObject(anyString(), any(RowMapper.class), args.capture());
        assertThat(args.getAllValues().toString()).isNotEmpty();
        Mockito.doThrow(new EmptyResultDataAccessException(1)).when(this.captured).queryForObject(anyString(), any(RowMapper.class),
                any(Object[].class));
        assertThrows(LoanNotFoundException.class, () -> this.list.retrieveOne(8L));
        rows(loan);
        assertThat(this.list.retrieveGLIMChildLoansByGLIMParentAccount("G1")).containsExactly(loan);
    }

    // ---- lists for the nightly jobs

    @Test
    void loansWithAnOverdueInstalmentAreRecalculated() {
        loan(1, 20, "2026-12-14");
        loan(2, 30, "2026-12-14");
        loan(3, 20, "2026-12-15");
        loan(4, 20, "2026-12-14");
        this.database.update("UPDATE m_loan SET interest_recalcualated_on = '2026-12-15' WHERE id = 4");
        loan(5, 20, "2026-12-14");
        this.database.update("UPDATE m_loan SET is_npa = TRUE WHERE id = 5");
        assertThat(this.reads.fetchLoansForInterestRecalculation()).as("also without a tranche still to pay out")
                .containsExactlyInAnyOrder(1L, 2L);
        this.database.update("INSERT INTO m_loan_disbursement_detail VALUES (3, '2026-12-14', NULL, FALSE)");
        assertThat(this.reads.fetchLoansForInterestRecalculation()).contains(3L);
        this.database.update("UPDATE m_loan_disbursement_detail SET is_reversed = TRUE");
        assertThat(this.reads.fetchLoansForInterestRecalculation()).doesNotContain(3L);

        assertThat(this.reads.fetchLoansForInterestRecalculation(10, 0L, ".%")).containsExactly(1L, 2L);
        assertThat(this.reads.fetchLoansForInterestRecalculation(1, 0L, ".%")).containsExactly(1L);
        assertThat(this.reads.fetchLoansForInterestRecalculation(10, 1L, ".%")).containsExactly(2L);
        assertThat(this.reads.fetchLoansForInterestRecalculation(10, 0L, ".2.%")).containsExactly(1L);
    }

    @Test
    void compoundedInterestNotYetPosted() {
        loan(1, 20, "2026-12-14");
        this.database.update("UPDATE m_loan_recalculation_details SET is_compounding_to_be_posted_as_transaction = TRUE");
        this.database.update("INSERT INTO m_loan_interest_recalculation_additional_details VALUES (1, '2026-12-14')");
        assertThat(this.reads.retrieveLoanIdsWithPendingIncomePostingTransactions()).containsExactly(1L);
        this.database.update("INSERT INTO m_loan_transaction VALUES (1, 19, '2026-12-14', FALSE)");
        assertThat(this.reads.retrieveLoanIdsWithPendingIncomePostingTransactions()).isEmpty();
    }

    @Test
    void installmentsOverdueForAPenalty() {
        loan(1, 20, "2026-12-13");
        loan(2, 20, "2026-12-01");
        loan(3, 20, "2026-12-14");
        this.database.update("INSERT INTO m_charge VALUES (9, 10, 1, 9), (8, 10, 1, 1)");
        this.database.update("INSERT INTO m_product_loan_charge VALUES (5, 9), (5, 8)");
        assertThat(this.reads.retrieveAllLoansWithOverdueInstallments(1L, true)).extracting(OverdueLoanScheduleData::getLoanId)
                .containsExactlyInAnyOrder(1L, 2L);
        assertThat(this.reads.retrieveAllLoansWithOverdueInstallments(1L, false)).as("only the day it became due")
                .extracting(OverdueLoanScheduleData::getLoanId).containsExactly(1L);
    }

    @Test
    void penaltiesOfOneLoan() {
        final Loan loan = mock(Loan.class);
        assertThat(this.reads.retrieveAllOverdueInstallmentsForLoan(loan)).as("not open").isEmpty();
        when(loan.isOpen()).thenReturn(true);
        when(loan.getId()).thenReturn(1L);
        when(loan.getCurrency()).thenReturn(USD);
        final LoanProduct product = mock(LoanProduct.class);
        when(loan.getLoanProduct()).thenReturn(product);
        when(product.getCharges()).thenReturn(List.of());
        assertThat(this.reads.retrieveAllOverdueInstallmentsForLoan(loan)).as("no penalty").isEmpty();
        final Charge penalty = mock(Charge.class);
        when(penalty.getChargeTimeType()).thenReturn(9);
        when(penalty.isLoanCharge()).thenReturn(true);
        when(penalty.getAmount()).thenReturn(BigDecimal.TEN);
        when(product.getCharges()).thenReturn(List.of(penalty));
        when(this.configuration.retrievePenaltyWaitPeriod()).thenReturn(1L);
        final LoanRepaymentScheduleInstallment met = instalment(1, TODAY.minusDays(9));
        when(met.isObligationsMet()).thenReturn(true);
        final LoanRepaymentScheduleInstallment recalculated = instalment(2, TODAY.minusDays(9));
        when(recalculated.isRecalculatedInterestComponent()).thenReturn(true);
        final List<LoanRepaymentScheduleInstallment> schedule = List.of(met, recalculated, instalment(3, TODAY.minusDays(9)),
                instalment(4, TODAY.minusDays(1)), instalment(5, TODAY));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(schedule);
        assertThat(this.reads.retrieveAllOverdueInstallmentsForLoan(loan)).extracting(OverdueLoanScheduleData::getPeriodNumber)
                .containsExactly(4);
        when(this.configuration.isBackdatePenaltiesEnabled()).thenReturn(true);
        assertThat(this.reads.retrieveAllOverdueInstallmentsForLoan(loan)).extracting(OverdueLoanScheduleData::getPeriodNumber)
                .containsExactly(3, 4);
    }

    @Test
    void smallFacts() {
        this.database.update("INSERT INTO m_loan (id, product_id) VALUES (1, 5), (2, 6), (3, 7)");
        assertTrue(this.reads.isGuaranteeRequired(1L));
        assertFalse(this.reads.isGuaranteeRequired(2L));
        assertFalse(this.reads.isGuaranteeRequired(3L));
        assertEquals(3, this.reads.retrieveNumberOfActiveLoans());
        this.database.update(
                "INSERT INTO m_loan_transaction VALUES (1, 2, '2026-02-01', FALSE), (1, 2, '2026-01-05', FALSE), (1, 1, '2026-01-01',"
                        + " FALSE)");
        assertEquals(LocalDate.of(2026, 1, 5), this.reads.retrieveMinimumDateOfRepaymentTransaction(1L));
        when(this.loans.getNumberOfRepayments(1L)).thenReturn(4);
        assertEquals(4, this.reads.retrieveNumberOfRepayments(1L));
        final LoanRepaymentScheduleInstallment instalment = instalment(3, TODAY);
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(instalment.getLoan()).thenReturn(loan);
        final Money due = Money.of(USD, BigDecimal.TEN);
        when(instalment.getTotalOutstanding(USD)).thenReturn(due);
        when(this.loans.getLoanRepaymentScheduleInstallments(1L)).thenReturn(List.of(instalment));
        assertThat(this.reads.getRepaymentDataResponse(1L)).hasSize(1);
    }

    // ---- templates

    @Test
    void applicationTemplates() {
        final ClientData client = mock(ClientData.class);
        when(this.clients.retrieveOne(20L)).thenReturn(client);
        final GroupGeneralData group = mock(GroupGeneralData.class);
        when(this.groups.retrieveOne(30L)).thenReturn(group);
        assertEquals(TODAY, this.reads.retrieveTemplateWithClientAndProductDetails(20L, null).getExpectedDisbursementDate());
        assertSame(group, this.reads.retrieveTemplateWithGroupAndProductDetails(30L, null).getGroup());
        assertSame(group, this.reads.retrieveTemplateWithCompleteGroupAndProductDetails(30L, null).getGroup());
        when(this.clients.retrieveClientMembersOfGroup(30L)).thenReturn(List.of(client));
        assertThat(this.reads.retrieveTemplateWithCompleteGroupAndProductDetails(30L, null).getGroup()).isNotSameAs(group);
        final LoanProductData product = mock(LoanProductData.class, Mockito.RETURNS_DEEP_STUBS);
        when(this.products.retrieveLoanProduct(5L)).thenReturn(product);
        this.reads.retrieveTemplateWithClientAndProductDetails(20L, 5L);
        this.reads.retrieveTemplateWithGroupAndProductDetails(30L, 5L);
        this.reads.retrieveTemplateWithCompleteGroupAndProductDetails(30L, 5L);
        verify(this.products, Mockito.times(3)).retrieveLoanProduct(5L);
    }

    @Test
    void officersAndMeetings() {
        final List<StaffData> own = List.of(mock(StaffData.class));
        final List<StaffData> above = List.of(mock(StaffData.class), mock(StaffData.class));
        when(this.staff.retrieveAllLoanOfficersInOfficeById(2L)).thenReturn(own);
        when(this.staff.retrieveAllStaffInOfficeAndItsParentOfficeHierarchy(2L, true)).thenReturn(above);
        assertNull(this.reads.retrieveAllowedLoanOfficers(null, true));
        assertSame(own, this.reads.retrieveAllowedLoanOfficers(2L, true));
        assertSame(above, this.reads.retrieveAllowedLoanOfficers(2L, false));
        when(this.calendars.retrieveParentCalendarsByEntity(anyLong(), anyInt(), any())).thenReturn(List.of(mock(CalendarData.class)));
        when(this.calendars.retrieveCalendarsByEntity(anyLong(), anyInt(), any())).thenReturn(List.of(mock(CalendarData.class)));
        when(this.calendars.updateWithRecurringDates(any()))
                .thenAnswer(call -> new ArrayList<>(call.<Collection<CalendarData>>getArgument(0)));
        assertThat(this.reads.retrieveCalendars(30L)).hasSize(2);
    }

    @Test
    void ratesOfAFloatingRateLoan() {
        final LoanAccountData loan = mock(LoanAccountData.class, Mockito.RETURNS_DEEP_STUBS);
        when(loan.isLoanProductLinkedToFloatingRate()).thenReturn(false);
        assertNull(this.reads.retrieveLoanInterestRatePeriodData(loan));
        when(loan.isLoanProductLinkedToFloatingRate()).thenReturn(true);
        when(loan.getLoanProductId()).thenReturn(5L);
        when(loan.getInterestRateDifferential()).thenReturn(BigDecimal.ONE);
        when(loan.getTimeline().getDisbursementDate()).thenReturn(TODAY);
        final LoanProductData product = mock(LoanProductData.class);
        when(product.getInterestRateDifferential()).thenReturn(new BigDecimal("2"));
        when(this.products.retrieveLoanProductFloatingDetails(5L)).thenReturn(product);
        final InterestRatePeriodData later = rate(TODAY.plusDays(5), null);
        final InterestRatePeriodData atStart = rate(TODAY.minusDays(30), new BigDecimal("4"));
        final InterestRatePeriodData older = rate(TODAY.minusDays(60), null);
        when(this.floatingRates.retrieveInterestRatePeriods(5L)).thenReturn(List.of(later, atStart, older));

        when(loan.isFloatingInterestRate()).thenReturn(false);
        assertThat(this.reads.retrieveLoanInterestRatePeriodData(loan)).as("fixed at the rate of the first day").containsExactly(atStart);
        assertThat(atStart.getEffectiveInterestRate()).as("1 + 2 + 10 + 4").isEqualByComparingTo("17");
        assertEquals(TODAY, atStart.getFromDate());
        when(loan.isFloatingInterestRate()).thenReturn(true);
        assertThat(this.reads.retrieveLoanInterestRatePeriodData(loan)).containsExactly(later, atStart);
        assertThat(later.getEffectiveInterestRate()).isEqualByComparingTo("13");
        when(loan.getTimeline()).thenReturn(null);
        assertThat(this.reads.retrieveLoanInterestRatePeriodData(loan)).isEmpty();
    }

    // ---- set-up

    private static InterestRatePeriodData rate(final LocalDate from, final BigDecimal base) {
        return new InterestRatePeriodData(from, BigDecimal.TEN, true, from, base);
    }

    private static LoanRepaymentScheduleInstallment instalment(final int number, final LocalDate due) {
        final LoanRepaymentScheduleInstallment instalment = mock(LoanRepaymentScheduleInstallment.class);
        when(instalment.getInstallmentNumber()).thenReturn(number);
        when(instalment.getDueDate()).thenReturn(due);
        when(instalment.isOverdueOn(any())).thenAnswer(call -> due.isBefore(call.getArgument(0)));
        when(instalment.getPrincipalOutstanding(USD)).thenAnswer(call -> Money.of(USD, BigDecimal.TEN));
        when(instalment.getInterestOutstanding(USD)).thenAnswer(call -> Money.of(USD, BigDecimal.ONE));
        return instalment;
    }

    /** An active loan with interest recalculation and one unpaid instalment. */
    private void loan(final long id, final long client, final String due) {
        this.database.update("INSERT INTO m_loan (id, client_id, product_id, loan_status_id) VALUES (?, ?, 5, 300)", id, client);
        this.database.update("INSERT INTO m_loan_repayment_schedule (id, loan_id, installment, duedate) VALUES (?, ?, 1, CAST(? AS DATE))",
                id, id, due);
        this.database.update("INSERT INTO m_loan_recalculation_details (loan_id) VALUES (?)", id);
    }

    private void rows(final LoanAccountData... rows) {
        doReturn(List.of(rows)).when(this.captured).query(anyString(), any(RowMapper.class), any(Object[].class));
    }

    private record Query(String sql, List<Object> args) {
    }

    /** The last list query. */
    private Query query() {
        final var calls = Mockito.mockingDetails(this.captured).getInvocations().stream()
                .filter(call -> "query".equals(call.getMethod().getName())).toList();
        final Object[] arguments = calls.get(calls.size() - 1).getArguments();
        final List<Object> values = new ArrayList<>();
        for (int i = 2; i < arguments.length; i++) {
            if (arguments[i] instanceof Object[] many) {
                values.addAll(List.of(many));
            } else {
                values.add(arguments[i]);
            }
        }
        return new Query((String) arguments[0], values);
    }

    private MicropayLoanReadPlatformServiceImpl service(final JdbcTemplate jdbc) {
        final DatabaseTypeResolver type = mock(DatabaseTypeResolver.class);
        when(type.isPostgreSQL()).thenReturn(true);
        final DatabaseSpecificSQLGenerator sql = Mockito.spy(new DatabaseSpecificSQLGenerator(type, null));
        // H2 cannot work out the type of "? * INTERVAL '1 day'"
        Mockito.doAnswer(call -> "DATEADD('DAY', -CAST(" + call.getArgument(1) + " AS INT), CAST(" + call.getArgument(0) + " AS DATE))")
                .when(sql).subDate(anyString(), anyString(), anyString());
        return new MicropayLoanReadPlatformServiceImpl(jdbc, this.context, this.loans, this.products, this.clients, this.groups,
                this.calendars, this.staff, new PaginationHelper(sql, type), this.floatingRates, this.configuration,
                mock(ColumnValidator.class), sql, this.delinquency, null, null, null, null, null, null, null, null, null, null, null,
                this.crossBranch, null);
    }

    private static JdbcTemplate database() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("loan-schema.sql")).execute(source);
        return new JdbcTemplate(source);
    }
}
