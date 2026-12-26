/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.OrganisationDatabase;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.organisation.teller.data.CashierData;
import org.apache.fineract.organisation.teller.data.CashierTransactionData;
import org.apache.fineract.organisation.teller.data.CashierTransactionsWithSummaryData;
import org.apache.fineract.organisation.teller.data.TellerData;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.exception.TellerNotFoundException;
import org.apache.fineract.organisation.teller.service.CashierAccessReadService;
import org.apache.fineract.organisation.teller.service.CashierLegalTenderReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a till holds and which tills a user sees; the rows are in organisation-schema.sql. */
class TellerManagementReadTest {

    /** Mary's assignments: 50 from 1 to 10 December, 51 from 11 to 20 December. */
    private static final long FIRST = 50L;
    private static final long SECOND = 51L;
    private static final long JOHNS = 52L;
    private static final long JINJA = 60L;
    private static final long MARY = 120L;
    private static final long JOHN = 121L;

    private final OrganisationDatabase db = new OrganisationDatabase();
    private final OfficeReadPlatformService offices = mock(OfficeReadPlatformService.class);
    private final StaffReadService staff = mock(StaffReadService.class);
    private final CashierAccessReadService access = mock(CashierAccessReadService.class);
    private final CashierLegalTenderReadPlatformService notes = mock(CashierLegalTenderReadPlatformService.class);
    private final MicropayTellerManagementReadPlatformServiceImpl reads = new MicropayTellerManagementReadPlatformServiceImpl(this.db.jdbc,
            this.db.context, this.offices, this.staff, mock(CurrencyReadPlatformService.class), this.db.sql, this.db.pages,
            mock(SqlValidator.class), this.access, this.notes);
    private long nextId = 1000;

    @BeforeEach
    void readsEveryCashier() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        when(this.access.canReadAllCashiersForCurrentUser()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    // ---- rows

    private void till(final long cashier, final int type, final int amount, final String date, final String created) {
        this.db.jdbc.update(
                "insert into m_cashier_transactions values (?, ?, ?, ?, cast(? as date), 'n', null, null, cast(? as timestamp), 'UGX')",
                this.nextId++, cashier, type, amount, date, created);
    }

    private long loan(final int type, final int amount, final String date, final long user) {
        final long id = this.nextId++;
        this.db.jdbc.update("insert into m_loan_transaction (id, loan_id, transaction_type_enum, amount, transaction_date, created_by, "
                + "created_on_utc, payment_detail_id) values (?, 40, ?, ?, cast(? as date), ?, timestamp with time zone '2026-12-05 10:00:00+00', 1)",
                id, type, amount, date, user);
        return id;
    }

    private long savings(final int type, final int amount, final String date, final long user) {
        final long id = this.nextId++;
        this.db.jdbc.update(
                "insert into m_savings_account_transaction (id, savings_account_id, transaction_type_enum, amount, transaction_date, "
                        + "created_by, created_on_utc, payment_detail_id) values (?, 70, ?, ?, cast(? as date), ?, timestamp with time zone '2026-12-05 11:00:00+00', 1)",
                id, type, amount, date, user);
        return id;
    }

    private void client(final int type, final int amount, final String date, final long user) {
        this.db.jdbc.update(
                "insert into m_client_transaction (id, client_id, transaction_type_enum, amount, transaction_date, currency_code, "
                        + "created_by, created_on_utc, payment_detail_id) values (?, 10, ?, ?, cast(? as date), 'UGX', ?, timestamp with time zone '2026-12-05 12:00:00+00', 1)",
                this.nextId++, type, amount, date, user);
    }

    private void replaces(final long replacement, final long... replaced) {
        this.db.jdbc.update("update m_loan_transaction set is_reversed = true where id = ?", replaced[0]);
        for (long id : replaced) {
            this.db.jdbc.update("insert into m_loan_transaction_relation (from_loan_transaction_id, to_loan_transaction_id, "
                    + "relation_type_enum) values (?, ?, 3)", replacement, id);
        }
    }

    private int net(final long cashier) {
        final int net = this.reads.retrieveCashierNetCash(cashier, "UGX").intValueExact();
        assertThat(summary(cashier, null, null).getNetCash()).as("the summary agrees").isEqualByComparingTo(String.valueOf(net));
        return net;
    }

    private CashierTransactionsWithSummaryData summary(final long cashier, final LocalDate from, final LocalDate to) {
        return this.reads.retrieveCashierTransactionsWithSummary(cashier, false, from, to, "UGX", page(null, null));
    }

    private Page<CashierTransactionData> list(final long cashier, final LocalDate from, final LocalDate to, final Integer offset,
            final Integer limit) {
        return this.reads.retrieveCashierTransactions(cashier, false, from, to, "UGX", page(offset, limit));
    }

    private static SearchParameters page(final Integer offset, final Integer limit) {
        return SearchParameters.builder().offset(offset).limit(limit).build();
    }

    private static List<String> lines(final Page<CashierTransactionData> page) {
        return page.getPageItems().stream().map(t -> t.getTxnType().getId() + " " + t.getTxnAmount().intValueExact()).toList();
    }

    // ---- what the till holds

    @Test
    void aTillHoldsWhatWasAllocatedPlusCashInLessCashOut() {
        till(FIRST, 101, 1000, "2026-12-01", "2026-12-01 08:00:00");
        till(FIRST, 102, 300, "2026-12-02", "2026-12-02 08:00:00");
        till(FIRST, 103, 10, "2026-12-02", "2026-12-02 08:00:00");
        till(FIRST, 104, 20, "2026-12-02", "2026-12-02 08:00:00");
        till(FIRST, 106, 5, "2026-12-02", "2026-12-02 08:00:00");
        till(FIRST, 107, 7, "2026-12-02", "2026-12-02 08:00:00");
        loan(1, 200, "2026-12-03", MARY);
        loan(2, 50, "2026-12-03", MARY);
        savings(1, 80, "2026-12-03", MARY);
        savings(2, 30, "2026-12-03", MARY);
        client(1, 9, "2026-12-03", MARY);

        assertThat(net(FIRST)).isEqualTo(1000 - 300 + 10 - 20 - 200 + 50 + 80 - 30 + 9 - 5 + 7);
        final CashierTransactionsWithSummaryData all = summary(FIRST, null, null);
        assertThat(all.getSumCashAllocation()).isEqualByComparingTo("1000");
        assertThat(all.getSumCashSettlement()).isEqualByComparingTo("300");
        assertThat(all.getSumInwardCash()).isEqualByComparingTo("149");
        assertThat(all.getSumOutwardCash()).isEqualByComparingTo("250");
        assertThat(all.getTellerName()).isEqualTo("Kampala till");
        assertThat(all.getOfficeName()).isEqualTo("Kampala");
        assertThat(all.getPeriodSummary()).isNull();
    }

    @Test
    void anEmptyTillHoldsNothing() {
        assertThat(net(FIRST)).isZero();
    }

    @Test
    void cashSettledOnTheLastDayOrLaterLeavesTheTill() {
        till(FIRST, 101, 100, "2026-12-01", "2026-11-30 16:00:00");
        till(FIRST, 102, 40, "2026-12-10", "2026-12-10 17:30:00");
        assertThat(net(FIRST)).isEqualTo(60);

        till(FIRST, 102, 60, "2026-12-11", "2026-12-11 08:00:00");
        assertThat(net(FIRST)).isZero();
        assertThat(lines(list(FIRST, null, null, null, null))).containsExactly("101 100", "102 40", "102 60");
    }

    @Test
    void customerCashCountsInTheAssignmentOfItsDayOnly() {
        loan(2, 10, "2026-12-10", MARY);
        loan(2, 7, "2026-12-11", MARY);
        savings(1, 100, "2026-12-10", MARY);
        savings(1, 70, "2026-12-11", MARY);
        client(1, 1000, "2026-12-10", MARY);
        client(1, 700, "2026-12-11", MARY);

        assertThat(net(FIRST)).isEqualTo(1110);
        assertThat(net(SECOND)).isEqualTo(777);
        assertThat(lines(list(FIRST, null, null, null, null))).containsExactly("103 10", "103 100", "103 1000");
        assertThat(lines(list(SECOND, null, null, null, null))).containsExactly("103 7", "103 70", "103 700");
    }

    @Test
    void cashRefundedToABorrowerLeavesTheTill() {
        loan(2, 500, "2026-12-05", MARY);
        loan(16, 1, "2026-12-05", MARY);
        loan(18, 20, "2026-12-05", MARY);
        loan(20, 300, "2026-12-05", MARY);
        loan(28, 4, "2026-12-05", MARY);

        assertThat(net(FIRST)).isEqualTo(500 - 321 + 4);
        final Page<CashierTransactionData> list = list(FIRST, null, null, null, null);
        assertThat(lines(list)).containsExactly("103 500", "104 1", "104 20", "104 300", "103 4");
        assertThat(list.getPageItems()).extracting(CashierTransactionData::getTxnNote)
                .anyMatch(note -> note.startsWith("CREDIT_BALANCE_REFUND, Loan:40-L-40"))
                .anyMatch(note -> note.startsWith("DOWN_PAYMENT, Loan:40-L-40"));
    }

    @Test
    void aReplacedRepaymentStaysWithTheTellerWhoTookTheCash() {
        final long taken = loan(2, 1100, "2026-12-08", MARY);
        final long once = loan(2, 1100, "2026-12-08", JOHN);
        replaces(once, taken);
        assertThat(net(FIRST)).isEqualTo(1100);
        assertThat(net(JOHNS)).isZero();

        final long twice = loan(2, 1100, "2026-12-08", 130L);
        replaces(twice, once, taken);
        assertThat(net(FIRST)).isEqualTo(1100);
        assertThat(net(JOHNS)).isZero();
        assertThat(net(JINJA)).isZero();
        assertThat(lines(list(FIRST, null, null, null, null))).containsExactly("103 1100");
    }

    @Test
    void onlyCashOfTheTellerCounts() {
        this.db.jdbc.update("update m_loan_transaction set is_reversed = true where id = ?", loan(2, 1, "2026-12-05", MARY));
        this.db.jdbc.update("update m_loan_transaction set payment_detail_id = 2 where id = ?", loan(2, 2, "2026-12-05", MARY));
        this.db.jdbc.update("update m_loan_transaction set payment_detail_id = null where id = ?", loan(2, 4, "2026-12-05", MARY));
        loan(2, 8, "2026-12-05", JOHN);
        this.db.jdbc.update("insert into m_account_transfer_transaction (id, to_loan_transaction_id) values (1, ?)",
                loan(2, 16, "2026-12-05", MARY));
        this.db.jdbc.update("update m_savings_account_transaction set is_reversal = true where id = ?", savings(1, 32, "2026-12-05", MARY));
        this.db.jdbc.update("update m_savings_account_transaction set is_reversed = true where id = ?", savings(1, 64, "2026-12-05", MARY));
        assertThat(net(FIRST)).isZero();
        assertThat(list(FIRST, null, null, null, null).getPageItems()).isEmpty();
        assertThat(this.reads.retrieveCashierNetCash(JOHNS, "USD")).isEqualByComparingTo("0");
    }

    @Test
    void aPeriodStartsWithWhatWasBroughtForward() {
        till(FIRST, 101, 1000, "2026-12-01", "2026-12-01 08:00:00");
        loan(2, 50, "2026-12-02", MARY);
        loan(1, 200, "2026-12-03", MARY);
        till(FIRST, 102, 100, "2026-12-03", "2026-12-03 17:00:00");
        till(FIRST, 101, 5, "2026-12-04", "2026-12-04 08:00:00");
        final LocalDate third = LocalDate.of(2026, 12, 3);

        final var day = summary(FIRST, third, third).getPeriodSummary();
        assertThat(day.openingBalance()).isEqualByComparingTo("1050");
        assertThat(day.outwardCash()).isEqualByComparingTo("200");
        assertThat(day.cashSettlement()).isEqualByComparingTo("100");
        assertThat(day.closingBalance()).isEqualByComparingTo("750");
        final var until = summary(FIRST, null, third).getPeriodSummary();
        assertThat(until.openingBalance()).isEqualByComparingTo("0");
        assertThat(until.closingBalance()).isEqualByComparingTo("750");
        final var since = summary(FIRST, third, null).getPeriodSummary();
        assertThat(since.closingBalance()).isEqualByComparingTo(this.reads.retrieveCashierNetCash(FIRST, "UGX"));
        assertThat(lines(list(FIRST, third, third, null, null))).containsExactlyInAnyOrder("104 200", "102 100");
    }

    @Test
    void theListSaysWhenEachLineWasMadeAndPagesWithoutRepeats() {
        for (int i = 1; i <= 4; i++) {
            loan(2, i, "2026-12-05", MARY);
        }
        final Page<CashierTransactionData> first = list(FIRST, null, null, 0, 3);
        final Page<CashierTransactionData> second = list(FIRST, null, null, 3, 3);
        assertThat(first.getTotalFilteredRecords()).isGreaterThanOrEqualTo(3);
        assertThat(lines(first)).containsExactly("103 1", "103 2", "103 3");
        assertThat(lines(second)).containsExactly("103 4");
        assertThat(lines(list(FIRST, null, null, null, 1))).containsExactly("103 1");
        assertThat(first.getPageItems()).allSatisfy(line -> {
            assertThat(line.getCreatedDate()).isNotNull();
            assertThat(line.getCurrencyCode()).isEqualTo("UGX");
        });
        verify(this.notes, org.mockito.Mockito.atLeastOnce()).enrichTransactionsWithLegalTenderLines(any());
    }

    // ---- who sees which till

    @Test
    void tellersOfTheUsersBranchesAreListed() {
        assertThat(this.reads.getTellers(null)).extracting(TellerData::getName).containsExactly("Kampala till", "Jinja till");
        assertThat(this.reads.getTellers(3L)).extracting(TellerData::getName).containsExactly("Jinja till");
        assertThat(this.reads.retrieveAllTellers(true)).hasSize(2);

        this.db.userOf(2, null, 100L);
        assertThat(this.reads.getTellers(null)).extracting(TellerData::getName).containsExactly("Kampala till");
        assertThat(this.reads.getTellers(3L)).isEmpty();
        assertThat(this.reads.findTeller(5L).getOfficeName()).isEqualTo("Kampala");
        assertThatThrownBy(() -> this.reads.findTeller(6L)).isInstanceOf(TellerNotFoundException.class);
    }

    @Test
    void aCashierOfAnotherBranchIsNotFound() {
        this.db.userOf(2, null, 100L);
        assertThat(this.reads.findCashier(JOHNS).getStartTime()).isEqualTo("08:00");
        assertThatThrownBy(() -> this.reads.findCashier(JINJA)).isInstanceOf(CashierNotFoundException.class);
        assertThatThrownBy(() -> list(JINJA, null, null, null, null)).isInstanceOf(CashierNotFoundException.class);
        assertThatThrownBy(() -> summary(JINJA, null, null)).isInstanceOf(CashierNotFoundException.class);
        assertThat(this.reads.getCashiersForTeller(6L, null, null)).isEmpty();
        assertThat(this.reads.retrieveCashiersForTellers(5L)).hasSize(3);
    }

    @Test
    void theCashiersOfATillInAPeriod() {
        assertThat(cashiers(null, null)).containsExactlyInAnyOrder(50L, 51L, 52L);
        assertThat(cashiers("2026-12-10", "2026-12-10")).as("the last day counts").containsExactlyInAnyOrder(50L, 52L);
        assertThat(cashiers("2026-12-11", null)).containsExactlyInAnyOrder(51L, 52L);
        assertThat(cashiers(null, "2026-12-10")).containsExactlyInAnyOrder(50L, 52L);
        assertThat(cashiers("2027-01-01", "2027-01-31")).isEmpty();
        this.db.jdbc.update("update m_cashiers set start_date = null, end_date = null where id = 52");
        assertThat(cashiers("2027-01-01", "2027-01-31")).as("no dates, so always").containsExactly(52L);
    }

    private List<Long> cashiers(final String from, final String to) {
        return this.reads.getCashiersForTeller(5L, from == null ? null : LocalDate.parse(from), to == null ? null : LocalDate.parse(to))
                .stream().map(CashierData::getId).toList();
    }

    @Test
    void aCashierPlacedInAnotherBranchSeesTheirOwnTill() {
        this.db.userOf(2, 30L, 130L);
        assertThat(this.reads.findTeller(6L).getName()).isEqualTo("Jinja till");
        assertThat(this.reads.findCashier(JINJA).getStaffName()).isEqualTo("Babirye, Rose");
        assertThat(this.reads.retrieveCashiersForTellers(6L)).hasSize(1);
    }

    @Test
    void whoMayReadOnlyTheirOwnTillSeesNoOther() {
        when(this.access.canReadAllCashiersForCurrentUser()).thenReturn(false);
        this.db.userOf(2, 21L, JOHN);
        assertThat(this.reads.retrieveCashiersForTellers(5L)).extracting(CashierData::getId).containsExactly(JOHNS);
        this.db.userOf(2, null, 100L);
        assertThat(this.reads.retrieveCashiersForTellers(5L)).as("a user who is not staff has no till").isEmpty();
    }

    @Test
    void readingNeedsAPermission() {
        doThrow(new NoAuthorizationException("no")).when(this.access).validateCanAccessTellerOrCashierRead();
        assertThatThrownBy(() -> this.reads.findTeller(5L)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.reads.getTellers(2L)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.reads.findCashier(FIRST)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.reads.retrieveCashiersForTellers(5L)).isInstanceOf(NoAuthorizationException.class);
        doThrow(new CashierNotFoundException(JOHNS)).when(this.access).validateCanReadCashier(21L, JOHNS);
        org.mockito.Mockito.doNothing().when(this.access).validateCanAccessTellerOrCashierRead();
        assertThatThrownBy(() -> this.reads.findCashier(JOHNS)).isInstanceOf(CashierNotFoundException.class);
    }

    @Test
    void theCashierFormOffersStaffOfTheBranch() {
        when(this.offices.retrieveOffice(anyLong())).thenReturn(OfficeData.dropdown(2L, "Kampala", "Kampala"));
        final StaffData mary = mock(StaffData.class);
        when(this.staff.retrieveAllStaffForDropdown(2L)).thenReturn(List.of(mary));
        when(this.staff.retrieveAllStaffInOfficeAndItsParentOfficeHierarchy(1L, false)).thenReturn(List.of());

        final CashierData own = this.reads.retrieveCashierTemplate(2L, 5L, true);
        assertThat(own.getOfficeName()).isEqualTo("Kampala");
        assertThat(own.getTellerName()).isEqualTo("Kampala till");
        assertThat(own.getStaffOptions()).containsExactly(mary);
        assertThat(this.reads.retrieveCashierTemplate(null, 5L, false).getStaffOptions()).isNull();
        assertThat(this.reads.retrieveCashierTxnTemplate(FIRST).getCashierName()).isEqualTo("Akello, Mary");
    }
}
