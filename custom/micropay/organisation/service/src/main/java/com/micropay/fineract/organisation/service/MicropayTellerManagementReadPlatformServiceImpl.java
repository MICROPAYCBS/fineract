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
package com.micropay.fineract.organisation.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.organisation.teller.data.CashierData;
import org.apache.fineract.organisation.teller.data.CashierTransactionData;
import org.apache.fineract.organisation.teller.data.CashierTransactionTypeTotalsData;
import org.apache.fineract.organisation.teller.data.CashierTransactionsWithSummaryData;
import org.apache.fineract.organisation.teller.data.TellerData;
import org.apache.fineract.organisation.teller.domain.CashierTxnType;
import org.apache.fineract.organisation.teller.domain.TellerStatus;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.exception.TellerNotFoundException;
import org.apache.fineract.organisation.teller.service.CashierAccessReadService;
import org.apache.fineract.organisation.teller.service.CashierLegalTenderReadPlatformService;
import org.apache.fineract.organisation.teller.service.TellerManagementReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

@RequiredArgsConstructor
@Service
public class MicropayTellerManagementReadPlatformServiceImpl implements TellerManagementReadPlatformService {

    /** Cash paid back to the borrower: refund, refund of an active loan, refund of an overpaid loan. */
    private static final String LOAN_CASH_REFUNDS = "16, 18, 20";
    /** r_enum_value has no name for the last two. */
    private static final String LOAN_TXN_NAME = "case loan_txn.transaction_type_enum when 20 then 'CREDIT_BALANCE_REFUND' "
            + "when 28 then 'DOWN_PAYMENT' else renum.enum_value end";
    /**
     * Who took the cash. A repayment dated before others makes the system replace those with new transactions, which
     * are then created by the user who posted it. Each replacement refers to all the transactions it replaced (relation
     * type 3), and the first of them has the teller who took the cash.
     */
    private static final String LOAN_TXN_USER = " left join (select from_loan_transaction_id, min(to_loan_transaction_id) as first_id "
            + "from m_loan_transaction_relation where relation_type_enum = 3 group by from_loan_transaction_id) replaced "
            + "on replaced.from_loan_transaction_id = loan_txn.id left join m_loan_transaction first_txn on first_txn.id = replaced.first_id "
            + "left join m_appuser user_ on user_.id = coalesce(first_txn.created_by, loan_txn.created_by) ";

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final OfficeReadPlatformService officeReadPlatformService;
    private final StaffReadService staffReadPlatformService;
    private final CurrencyReadPlatformService currencyReadPlatformService;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final PaginationHelper paginationHelper;
    private final SqlValidator sqlValidator;
    private final CashierAccessReadService cashierAccessReadService;
    private final CashierLegalTenderReadPlatformService cashierLegalTenderReadPlatformService;

    private static final class TellerMapper implements RowMapper<TellerData> {

        String schema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append("t.id as id,t.office_id as office_id, t.name as teller_name, t.description as description, ");
            sqlBuilder.append("t.valid_from as start_date, t.valid_to as end_date, t.state as status, o.name as office_name, ");
            sqlBuilder.append("t.debit_account_id as debit_account_id, t.credit_account_id as credit_account_id ");
            sqlBuilder.append("from m_tellers t ");
            sqlBuilder.append("join m_office o on o.id = t.office_id ");

            return sqlBuilder.toString();
        }

        @Override
        public TellerData mapRow(final ResultSet rs, final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final Long officeId = rs.getLong("office_id");
            final String tellerName = rs.getString("teller_name");
            final String description = rs.getString("description");
            final String officeName = rs.getString("office_name");
            TellerStatus tellerStatus = null;
            final Integer status = rs.getInt("status");
            if (status != null) {
                tellerStatus = TellerStatus.fromInt(status);
            }
            final Long debitAccountId = rs.getLong("debit_account_id");
            final Long creditAccountId = rs.getLong("credit_account_id");

            final LocalDate startDate = JdbcSupport.getLocalDate(rs, "start_date");
            final LocalDate endDate = JdbcSupport.getLocalDate(rs, "end_date");

            return TellerData.instance(id, officeId, debitAccountId, creditAccountId, tellerName, description, startDate, endDate,
                    tellerStatus, officeName, null, null);
        }
    }

    /** A cashier in the user's branches, or the user's own assignment wherever it is. */
    private static final String IN_SCOPE = " and (o.hierarchy like ? or c.staff_id = ?)";

    private String usersBranches() {
        return this.context.authenticatedUser().getOffice().getHierarchy() + "%";
    }

    private Long usersStaffId() {
        final Long staffId = this.context.authenticatedUser().getStaffId();
        return staffId == null ? Long.valueOf(-1) : staffId;
    }

    private Long defaultToUsersOfficeIfNull(final Long officeId) {
        Long defaultOfficeId = officeId;
        if (defaultOfficeId == null) {
            defaultOfficeId = this.context.authenticatedUser().getOffice().getId();
        }
        return defaultOfficeId;
    }

    @Override
    public TellerData findTeller(final Long tellerId) {
        this.cashierAccessReadService.validateCanAccessTellerOrCashierRead();

        final TellerMapper tm = new TellerMapper();
        final String sql = "select " + tm.schema() + " where t.id = ? and (o.hierarchy like ? "
                + "or exists (select 1 from m_cashiers own where own.teller_id = t.id and own.staff_id = ?))";

        return this.jdbcTemplate.query(sql, tm, tellerId, usersBranches(), usersStaffId()).stream().findFirst() // NOSONAR
                .orElseThrow(() -> new TellerNotFoundException(tellerId));
    }

    @Override
    public Collection<TellerData> getTellers(Long officeId) {
        if (officeId == null) {
            return retrieveAllTellers(false);
        }
        this.cashierAccessReadService.validateCanAccessTellerOrCashierRead();
        final TellerMapper tm = new TellerMapper();
        final String sql = "select " + tm.schema() + "where o.hierarchy like ? and t.office_id = ? order by t.name";
        return this.jdbcTemplate.query(sql, tm, usersBranches(), officeId); // NOSONAR
    }

    @Override
    public Collection<CashierData> getCashiersForTeller(Long tellerId, LocalDate fromDate, LocalDate toDate) {
        // a cashier counts when any day of the assignment is in the window; a missing bound is open (FINERACT-3427)
        return retrieveCashiersForTellers(tellerId).stream()
                .filter(cashier -> toDate == null || cashier.getStartDate() == null || !cashier.getStartDate().isAfter(toDate))
                .filter(cashier -> fromDate == null || cashier.getEndDate() == null || !cashier.getEndDate().isBefore(fromDate)).toList();
    }

    @Override
    public Collection<CashierData> retrieveCashiersForTellers(final Long tellerId) {
        this.cashierAccessReadService.validateCanAccessTellerOrCashierRead();

        final CashierMapper cm = new CashierMapper();
        if (!this.cashierAccessReadService.canReadAllCashiersForCurrentUser()) {
            final String sql = "select " + cm.schema() + " where c.teller_id = ? and c.staff_id = ?";
            return this.jdbcTemplate.query(sql, cm, tellerId, usersStaffId()); // NOSONAR
        }
        final String sql = "select " + cm.schema() + " where c.teller_id = ?" + IN_SCOPE;
        return this.jdbcTemplate.query(sql, cm, tellerId, usersBranches(), usersStaffId()); // NOSONAR
    }

    @Override
    public CashierData findCashier(Long cashierId) {
        this.cashierAccessReadService.validateCanAccessTellerOrCashierRead();

        try {
            final CashierMapper cm = new CashierMapper();
            final String sql = "select " + cm.schema() + " where c.id = ?" + IN_SCOPE;

            final CashierData cashierData = this.jdbcTemplate.queryForObject(sql, cm, cashierId, usersBranches(), usersStaffId()); // NOSONAR
            this.cashierAccessReadService.validateCanReadCashier(cashierData.getStaffId(), cashierId);
            return cashierData;
        } catch (final EmptyResultDataAccessException e) {
            throw new CashierNotFoundException(cashierId, e);
        }
    }

    @Cacheable(value = "tellers", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#root.target.context.authenticatedUser().getOffice().getHierarchy()+'of')")
    public Collection<TellerData> retrieveAllTellers(final boolean includeAllTellers) {
        this.cashierAccessReadService.validateCanAccessTellerOrCashierRead();

        final AppUser currentUser = this.context.authenticatedUser();
        final String hierarchy = currentUser.getOffice().getHierarchy();
        String hierarchySearchString = null;
        if (includeAllTellers) {
            hierarchySearchString = "." + "%";
        } else {
            hierarchySearchString = hierarchy + "%";
        }
        final TellerMapper tm = new TellerMapper();
        final String sql = "select " + tm.schema() + "where o.hierarchy like ? order by o.hierarchy";

        return this.jdbcTemplate.query(sql, tm, new Object[] { hierarchySearchString }); // NOSONAR
    }

    @Override
    public CashierData retrieveCashierTemplate(Long officeId, Long tellerId, boolean staffInSelectedOfficeOnly) {
        this.cashierAccessReadService.validateCanAccessCashierAdminRead();

        final Long defaultOfficeId = defaultToUsersOfficeIfNull(officeId);

        final OfficeData officeData = this.officeReadPlatformService.retrieveOffice(defaultOfficeId);
        String officeName = "";
        if (officeData != null) {
            officeName = officeData.getName();
        }

        TellerData tellerData = findTeller(tellerId);
        String tellerName = "";
        if (tellerData != null) {
            tellerName = tellerData.getName();
        }

        Collection<StaffData> staffOptions = null;

        final boolean loanOfficersOnly = false;
        if (staffInSelectedOfficeOnly) {
            staffOptions = this.staffReadPlatformService.retrieveAllStaffForDropdown(defaultOfficeId);
        } else {
            staffOptions = this.staffReadPlatformService.retrieveAllStaffInOfficeAndItsParentOfficeHierarchy(defaultOfficeId,
                    loanOfficersOnly);
        }
        if (CollectionUtils.isEmpty(staffOptions)) {
            staffOptions = null;
        }

        return CashierData.template(officeId, officeName, tellerId, tellerName, staffOptions);
    }

    @Override
    public CashierTransactionData retrieveCashierTxnTemplate(Long cashierId) {
        String officeName = "";
        String tellerName = "";
        String cashierName = "";
        Long officeId = null;
        Long tellerId = null;
        LocalDate startDate = null;
        LocalDate endDate = null;

        CashierData cashierData = findCashier(cashierId);
        if (cashierData != null) {
            cashierName = cashierData.getStaffName();
            tellerId = cashierData.getTellerId();
            if (tellerId != null) {
                TellerData tellerData = findTeller(tellerId);
                if (tellerData != null) {
                    tellerName = tellerData.getName();
                    officeName = tellerData.getOfficeName();
                }
            }
            startDate = cashierData.getStartDate();
            endDate = cashierData.getEndDate();
        }
        // Fetching all currency type from m_organisation_currency table
        final Collection<CurrencyData> currencyOptions = this.currencyReadPlatformService.retrieveAllowedCurrencies();

        return CashierTransactionData.template(cashierId, tellerId, tellerName, officeId, officeName, cashierName, cashierData, startDate,
                endDate, currencyOptions);
    }

    @Override
    public CashierTransactionsWithSummaryData retrieveCashierTransactionsWithSummary(final Long cashierId, final boolean includeAllTellers,
            final LocalDate fromDate, final LocalDate toDate, final String currencyCode, final SearchParameters searchParameters) {

        findCashier(cashierId);

        sqlValidator.validate(searchParameters.getOrderBy());
        sqlValidator.validate(searchParameters.getSortOrder());
        final CashierTotals totals = loadCashierTotals(cashierId, currencyCode);

        final Page<CashierTransactionData> cashierTransactions = retrieveCashierTransactions(cashierId, includeAllTellers, fromDate, toDate,
                currencyCode, searchParameters);

        CashierTransactionData cashierTxnTemplate = retrieveCashierTxnTemplate(cashierId);

        CashierTransactionsWithSummaryData txnsWithSummary = CashierTransactionsWithSummaryData.instance(cashierTransactions,
                totals.alloc(), totals.cashIn(), totals.cashOut(), totals.settle(), cashierTxnTemplate.getOfficeName(),
                cashierTxnTemplate.getTellerId(), cashierTxnTemplate.getTellerName(), cashierTxnTemplate.getCashierId(),
                cashierTxnTemplate.getCashierName());
        txnsWithSummary.withVariances(totals.shortage(), totals.overage());
        if (fromDate != null || toDate != null) {
            txnsWithSummary.withPeriodSummary(loadPeriodSummary(cashierId, currencyCode, fromDate, toDate));
        }
        return txnsWithSummary;
    }

    /**
     * Cash movement inside a transaction date range, with the balance brought forward from before it. One pass over the
     * same rows the cumulative totals use, so the closing balance of a range that ends today equals net cash.
     */
    private CashierTransactionsWithSummaryData.PeriodSummary loadPeriodSummary(final Long cashierId, final String currencyCode,
            final LocalDate fromDate, final LocalDate toDate) {
        final CashierTransactionSummaryMapper ctsm = new CashierTransactionSummaryMapper();

        final List<Object> params = new ArrayList<>();
        final StringBuilder inRange = new StringBuilder("1 = 1");
        String beforeRange = "1 = 0";
        if (fromDate != null) {
            beforeRange = "txn_date < ?";
            params.add(fromDate);
            inRange.append(" and txn_date >= ?");
            params.add(fromDate);
        }
        if (toDate != null) {
            inRange.append(" and txn_date <= ?");
            params.add(toDate);
        }
        final String sql = "SELECT cash_txn_type, sum(case when " + beforeRange + " then txn_amount else 0 end) AS before_total, "
                + "sum(case when " + inRange + " then txn_amount else 0 end) AS period_total FROM " + ctsm.cashierTxnSummarySource()
                + " group by cash_txn_type LIMIT 1000";
        for (int i = 0; i < 4; i++) {
            params.add(cashierId);
            params.add(currencyCode);
        }

        final BigDecimal[] before = { BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO };
        final BigDecimal[] period = { BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO };
        this.jdbcTemplate.query(sql, rs -> { // NOSONAR
            final int index = periodTotalIndex(rs.getInt("cash_txn_type"));
            if (index >= 0) {
                before[index] = zeroIfNull(rs.getBigDecimal("before_total"));
                period[index] = zeroIfNull(rs.getBigDecimal("period_total"));
            }
        }, params.toArray());

        final BigDecimal openingBalance = before[0].add(before[1]).add(before[5]).subtract(before[2]).subtract(before[3])
                .subtract(before[4]);
        return CashierTransactionsWithSummaryData.PeriodSummary.of(fromDate, toDate, openingBalance, period[0], period[1], period[2],
                period[3], period[4], period[5]);
    }

    private static int periodTotalIndex(final int cashTxnType) {
        if (CashierTxnType.ALLOCATE.getId().equals(cashTxnType)) {
            return 0;
        } else if (CashierTxnType.INWARD_CASH_TXN.getId().equals(cashTxnType)) {
            return 1;
        } else if (CashierTxnType.OUTWARD_CASH_TXN.getId().equals(cashTxnType)) {
            return 2;
        } else if (CashierTxnType.SETTLE.getId().equals(cashTxnType)) {
            return 3;
        } else if (CashierTxnType.SHORTAGE.getId().equals(cashTxnType)) {
            return 4;
        } else if (CashierTxnType.OVERAGE.getId().equals(cashTxnType)) {
            return 5;
        }
        return -1;
    }

    private static BigDecimal zeroIfNull(final BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    @Override
    public BigDecimal retrieveCashierNetCash(final Long cashierId, final String currencyCode) {
        final CashierTotals totals = loadCashierTotals(cashierId, currencyCode);
        return totals.alloc().add(totals.cashIn()).add(totals.overage()).subtract(totals.cashOut()).subtract(totals.settle())
                .subtract(totals.shortage());
    }

    private CashierTotals loadCashierTotals(final Long cashierId, final String currencyCode) {

        final CashierTransactionSummaryMapper ctsm = new CashierTransactionSummaryMapper();
        final String sql = "SELECT " + ctsm.cashierTxnSummarySchema() + " LIMIT 1000";
        Collection<CashierTransactionTypeTotalsData> cashierTxnTypeTotals = this.jdbcTemplate.query(sql, ctsm, // NOSONAR
                new Object[] { cashierId, currencyCode, cashierId, currencyCode, cashierId, currencyCode, cashierId, currencyCode });

        Iterator<CashierTransactionTypeTotalsData> itr = cashierTxnTypeTotals.iterator();
        BigDecimal allocAmount = new BigDecimal(0);
        BigDecimal cashInAmount = new BigDecimal(0);
        BigDecimal cashOutAmount = new BigDecimal(0);
        BigDecimal settleAmount = new BigDecimal(0);
        BigDecimal shortageAmount = BigDecimal.ZERO;
        BigDecimal overageAmount = BigDecimal.ZERO;

        while (itr.hasNext()) {
            CashierTransactionTypeTotalsData total = itr.next();
            if (total != null) {
                if (total.getCashierTxnType().equals(CashierTxnType.ALLOCATE.getId())) {
                    allocAmount = total.getCashTotal();
                } else if (total.getCashierTxnType().equals(CashierTxnType.SETTLE.getId())) {
                    settleAmount = total.getCashTotal();
                } else if (total.getCashierTxnType().equals(CashierTxnType.INWARD_CASH_TXN.getId())) {
                    cashInAmount = total.getCashTotal();
                } else if (total.getCashierTxnType().equals(CashierTxnType.OUTWARD_CASH_TXN.getId())) {
                    cashOutAmount = total.getCashTotal();
                } else if (total.getCashierTxnType().equals(CashierTxnType.SHORTAGE.getId())) {
                    shortageAmount = total.getCashTotal();
                } else if (total.getCashierTxnType().equals(CashierTxnType.OVERAGE.getId())) {
                    overageAmount = total.getCashTotal();
                }
            }
        }
        return new CashierTotals(allocAmount, cashInAmount, cashOutAmount, settleAmount, shortageAmount, overageAmount);
    }

    private record CashierTotals(BigDecimal alloc, BigDecimal cashIn, BigDecimal cashOut, BigDecimal settle, BigDecimal shortage,
            BigDecimal overage) {
    }

    @Override
    public Page<CashierTransactionData> retrieveCashierTransactions(final Long cashierId, final boolean includeAllTellers,
            final LocalDate fromDate, final LocalDate toDate, final String currencyCode, final SearchParameters searchParameters) {

        findCashier(cashierId);

        sqlValidator.validate(searchParameters.getOrderBy());
        sqlValidator.validate(searchParameters.getSortOrder());

        final CashierTransactionMapper ctm = new CashierTransactionMapper();

        final List<Object> params = new ArrayList<>(
                List.of(cashierId, currencyCode, cashierId, currencyCode, cashierId, currencyCode, cashierId, currencyCode));
        final StringBuilder dateFilter = new StringBuilder();
        if (fromDate != null) {
            dateFilter.append(" and txn_date >= ?");
            params.add(fromDate);
        }
        if (toDate != null) {
            dateFilter.append(" and txn_date <= ?");
            params.add(toDate);
        }

        String sql = "SELECT * FROM (SELECT * FROM (SELECT " + ctm.cashierTxnSchema()
                + " WHERE txn.cashier_id = ? AND txn.currency_code = ? " + ")  cashier_txns " + " union (select " + ctm.savingsTxnSchema()
                + " where sav_txn.is_reversed = false and sav_txn.is_reversal = false and c.id = ? and sav.currency_code = ? "
                + "and sav_txn.transaction_date between c.start_date and c.end_date "
                + " and renum.enum_value in ('deposit','withdrawal fee', 'Pay Charge', 'withdrawal', 'Annual Fee', 'Waive Charge', 'Interest Posting', 'Overdraft Interest') "
                + " and payType.is_cash_payment = true AND acnttrans.id IS NULL ) " + " union (select " + ctm.loansTxnSchema()
                + " where loan_txn.is_reversed = false and c.id = ? and loan.currency_code = ? "
                + "and loan_txn.transaction_date between c.start_date and c.end_date "
                + " and (renum.enum_value IN ('REPAYMENT_AT_DISBURSEMENT','REPAYMENT', 'RECOVERY_REPAYMENT','DISBURSEMENT', 'CHARGE_PAYMENT', 'WAIVE_CHARGES', 'WAIVE_INTEREST', 'WRITEOFF') "
                + " or loan_txn.transaction_type_enum in (28, " + LOAN_CASH_REFUNDS + ")) " + " and payType.is_cash_payment = true "
                + " AND acnttrans.id IS NULL ) " + " union (select " + ctm.clientTxnSchema()
                + " where cli_txn.is_reversed = false and c.id = ? and cli_txn.currency_code = ? " + "and cli_txn.transaction_date "
                + " between c.start_date and c.end_date and renum.enum_value IN ('PAY_CHARGE', 'WAIVE_CHARGE') "
                + " and payType.is_cash_payment = true ) ) all_txns where 1 = 1" + dateFilter
                + " order by created_date, entity_type, txn_id ";

        if (searchParameters.hasLimit()) {
            sql += " ";
            if (searchParameters.hasOffset()) {
                sql += sqlGenerator.limit(searchParameters.getLimit(), searchParameters.getOffset());
            } else {
                sql += sqlGenerator.limit(searchParameters.getLimit());
            }
        }
        // return this.jdbcTemplate.query(sql, ctm, new Object[] { cashierId,
        // currencyCode, hierarchySearchString, cashierId, currencyCode,
        // hierarchySearchString, cashierId, currencyCode,
        // hierarchySearchString, cashierId, currencyCode, hierarchySearchString
        // });
        final Page<CashierTransactionData> page = this.paginationHelper.fetchPage(this.jdbcTemplate, sql, params.toArray(), ctm);
        this.cashierLegalTenderReadPlatformService.enrichTransactionsWithLegalTenderLines(page.getPageItems());
        return page;
    }

    private static final class CashierMapper implements RowMapper<CashierData> {

        String schema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append("c.id as id,c.teller_id as teller_id, t.name as teller_name, c.description as description, ");
            sqlBuilder.append("c.staff_id as staff_id, s.display_name as staff_name,  ");
            sqlBuilder.append("c.start_date as start_date, c.end_date as end_date,  ");
            sqlBuilder.append("c.full_day as full_day, c.start_time as start_time, c.end_time as end_time ");
            sqlBuilder.append("from m_cashiers c ");
            sqlBuilder.append("join m_tellers t on t.id = c.teller_id ");
            sqlBuilder.append("join m_staff s on s.id = c.staff_id ");
            sqlBuilder.append("join m_office o on o.id = t.office_id ");

            return sqlBuilder.toString();
        }

        @Override
        public CashierData mapRow(final ResultSet rs, final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final Long tellerId = rs.getLong("teller_id");
            final String tellerName = rs.getString("teller_name");
            final Long staffId = rs.getLong("staff_id");
            final String staffName = rs.getString("staff_name");
            final String description = rs.getString("description");

            final LocalDate startDate = JdbcSupport.getLocalDate(rs, "start_date");
            final LocalDate endDate = JdbcSupport.getLocalDate(rs, "end_date");
            final Boolean fullDay = rs.getBoolean("full_day");
            final String startTime = rs.getString("start_time");
            final String endTime = rs.getString("end_time");

            return CashierData.instance(id, null, null, staffId, staffName, tellerId, tellerName, description, startDate, endDate, fullDay,
                    startTime, endTime);
        }
    }

    private static final class CashierTransactionMapper implements RowMapper<CashierTransactionData> {

        String cashierTxnSchema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append(" txn.id AS txn_id, txn.cashier_id AS cashier_id, ");
            sqlBuilder.append(" txn.txn_type AS txn_type, ");
            sqlBuilder.append(" txn.txn_amount AS txn_amount, txn.txn_date AS txn_date, txn.txn_note as txn_note, ");
            sqlBuilder.append(" txn.entity_type AS entity_type, txn.entity_id AS entity_id, txn.created_date AS created_date, ");
            sqlBuilder.append(" txn.currency_code AS currency_code, ");
            sqlBuilder.append(
                    " o.id AS office_id, o.name AS office_name, t.id AS teller_id, t.name AS teller_name, s.display_name AS cashier_name ");
            sqlBuilder.append(" FROM m_cashier_transactions AS txn ");
            sqlBuilder.append(" left join m_cashiers c on c.id = txn.cashier_id ");
            sqlBuilder.append(" left join m_tellers t on t.id = c.teller_id ");
            sqlBuilder.append(" left join m_office o on o.id = t.office_id ");
            sqlBuilder.append(" left join m_staff s on s.id = c.staff_id ");

            return sqlBuilder.toString();
        }

        String savingsTxnSchema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append(" sav_txn.id as txn_id, null as cashier_id, ");
            sqlBuilder.append(" case ");
            sqlBuilder.append("     when renum.enum_value in ('deposit','withdrawal fee', 'Pay Charge', 'Annual Fee') ");
            sqlBuilder.append("         then 103 ");
            sqlBuilder
                    .append("     when renum.enum_value in ('withdrawal', 'Waive Charge', 'Interest Posting', 'Overdraft Interest', '') ");
            sqlBuilder.append("         then 104 ");
            sqlBuilder.append("     else ");
            sqlBuilder.append("         105 ");
            sqlBuilder.append(" end as txn_type, ");
            sqlBuilder.append(" sav_txn.amount as txn_amount, sav_txn.transaction_date as txn_date, ");
            sqlBuilder.append(
                    " concat (renum.enum_value, ', Sav:', sav.id, '-', sav.account_no, ',Client:', cl.id, '-',cl.display_name) as txn_note, ");
            sqlBuilder.append(
                    " 'savings' as entity_type, sav.id as entity_id, coalesce(sav_txn.created_on_utc, sav_txn.created_date) as created_date, ");
            sqlBuilder.append(" sav.currency_code as currency_code, ");
            sqlBuilder.append(
                    " o.id as office_id, o.name as office_name, null as teller_id, null as teller_name, staff.display_name as cashier_name ");
            sqlBuilder.append(" from m_savings_account_transaction sav_txn ");
            sqlBuilder.append(
                    " left join r_enum_value renum on sav_txn.transaction_type_enum = renum.enum_id and renum.enum_name = 'savings_transaction_type_enum' ");
            sqlBuilder.append(" left join m_savings_account sav on sav_txn.savings_account_id = sav.id ");
            sqlBuilder.append(" left join m_client cl on sav.client_id = cl.id ");
            sqlBuilder.append(" left join m_office o on cl.office_id = o.id ");
            sqlBuilder.append(" left join m_appuser user_ on sav_txn.created_by = user_.id ");
            sqlBuilder.append(" left join m_staff staff on user_.staff_id = staff.id ");
            sqlBuilder.append(" left join m_cashiers c on c.staff_id = staff.id ");
            sqlBuilder.append(" left join m_payment_detail payDetails on payDetails.id = sav_txn.payment_detail_id ");
            sqlBuilder.append(" left join m_payment_type payType on payType.id = payDetails.payment_type_id ");
            sqlBuilder.append(" left join m_account_transfer_transaction acnttrans ");
            sqlBuilder.append(" on (acnttrans.from_savings_transaction_id = sav_txn.id ");
            sqlBuilder.append(" or acnttrans.to_savings_transaction_id = sav_txn.id) ");

            return sqlBuilder.toString();
        }

        String loansTxnSchema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append(" loan_txn.id as txn_id, c.id as cashier_id, ");
            sqlBuilder.append(" case ");
            sqlBuilder.append(
                    "     when renum.enum_value in ('REPAYMENT_AT_DISBURSEMENT','REPAYMENT', 'RECOVERY_REPAYMENT', 'CHARGE_PAYMENT') or loan_txn.transaction_type_enum = 28 ");
            sqlBuilder.append("         then 103 ");
            sqlBuilder.append(
                    "     when renum.enum_value in ('DISBURSEMENT', 'WAIVE_INTEREST', 'WRITEOFF', 'WAIVE_CHARGES') or loan_txn.transaction_type_enum in ("
                            + LOAN_CASH_REFUNDS + ") ");
            sqlBuilder.append("         then 104 ");
            sqlBuilder.append("     else ");
            sqlBuilder.append("         105 ");
            sqlBuilder.append(" end as cash_txn_type, ");
            sqlBuilder.append(" loan_txn.amount as txn_amount, loan_txn.transaction_date as txn_date, ");
            sqlBuilder.append(" concat (" + LOAN_TXN_NAME
                    + ", ', Loan:', loan.id, '-', loan.account_no, ',Client:', cl.id, '-',cl.display_name) as txn_note, ");
            sqlBuilder.append(
                    " 'loans' as entity_type, loan.id as entity_id, coalesce(loan_txn.created_on_utc, loan_txn.created_date) as created_date, ");
            sqlBuilder.append(" loan.currency_code as currency_code, ");
            sqlBuilder.append(
                    " o.id as office_id, o.name as office_name, null as teller_id, null as teller_name, staff.display_name as cashier_name ");
            sqlBuilder.append(" from m_loan_transaction loan_txn ");
            sqlBuilder.append(
                    " left join r_enum_value renum on loan_txn.transaction_type_enum = renum.enum_id and renum.enum_name = 'loan_transaction_type_enum' ");
            sqlBuilder.append(" left join m_loan loan on loan_txn.loan_id = loan.id ");
            sqlBuilder.append(" left join m_client cl on loan.client_id = cl.id ");
            sqlBuilder.append(" left join m_office o on cl.office_id = o.id ");
            sqlBuilder.append(LOAN_TXN_USER);
            sqlBuilder.append(" left join m_staff staff on user_.staff_id = staff.id ");
            sqlBuilder.append(" left join m_cashiers c on c.staff_id = staff.id ");
            sqlBuilder.append(" left join m_payment_detail payDetails on payDetails.id = loan_txn.payment_detail_id ");
            sqlBuilder.append(" left join m_payment_type payType on payType.id = payDetails.payment_type_id ");
            sqlBuilder.append(" left join m_account_transfer_transaction acnttrans ");
            sqlBuilder.append(" on (acnttrans.from_loan_transaction_id = loan_txn.id ");
            sqlBuilder.append(" or acnttrans.to_loan_transaction_id = loan_txn.id) ");

            return sqlBuilder.toString();
        }

        String clientTxnSchema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append(" cli_txn.id AS txn_id, c.id AS cashier_id, ");
            sqlBuilder.append(" case ");
            sqlBuilder.append(" when renum.enum_value in ('PAY_CHARGE') ");
            sqlBuilder.append(" then 103 ");
            sqlBuilder.append(" when renum.enum_value in ('WAIVE_CHARGE') ");
            sqlBuilder.append(" then 104 ");
            sqlBuilder.append(" else ");
            sqlBuilder.append(" 105 ");
            sqlBuilder.append(" end as cash_txn_type, ");
            sqlBuilder.append(" cli_txn.amount as txn_amount, cli_txn.transaction_date as txn_date, ");
            sqlBuilder.append(
                    " concat (renum.enum_value, ', Client:', cl.id, '-', cl.account_no, ',Client:', cl.id, '-',cl.display_name) as txn_note, ");
            sqlBuilder.append(
                    " 'client' as entity_type, cl.id as entity_id, coalesce(cli_txn.created_on_utc, cli_txn.created_date) as created_date, ");
            sqlBuilder.append(" cli_txn.currency_code as currency_code, ");
            sqlBuilder.append(
                    " o.id as office_id, o.name as office_name, null as teller_id, null as teller_name, staff.display_name as cashier_name ");
            sqlBuilder.append(" from m_client_transaction cli_txn ");
            sqlBuilder.append(
                    " left join r_enum_value renum on cli_txn.transaction_type_enum = renum.enum_id AND renum.enum_name = 'client_transaction_type_enum' ");
            sqlBuilder.append(" left join m_client cl on cli_txn.client_id = cl.id ");
            sqlBuilder.append(" left join m_office o on cl.office_id = o.id ");
            sqlBuilder.append(" left join m_appuser user_ on cli_txn.created_by = user_.id ");
            sqlBuilder.append(" left join m_staff staff on user_.staff_id = staff.id ");
            sqlBuilder.append(" left join m_cashiers c on c.staff_id = staff.id ");
            sqlBuilder.append(" left join m_payment_detail payDetails on payDetails.id = cli_txn.payment_detail_id ");
            sqlBuilder.append(" left join m_payment_type payType on payType.id = payDetails.payment_type_id ");

            return sqlBuilder.toString();
        }

        @Override
        public CashierTransactionData mapRow(final ResultSet rs, final int rowNum) throws SQLException {

            final Long id = rs.getLong("txn_id");
            final Long cashierId = rs.getLong("cashier_id");
            final Integer tType = rs.getInt("txn_type");
            final CashierTxnType txnType = CashierTxnType.getCashierTxnType(tType);
            final BigDecimal txnAmount = rs.getBigDecimal("txn_amount");
            final LocalDate txnLocalDate = JdbcSupport.getLocalDate(rs, "txn_date");
            final String txnNote = rs.getString("txn_note");
            final String entityType = rs.getString("entity_type");
            final Long entityId = rs.getLong("entity_id");
            final OffsetDateTime createdLocalDate = JdbcSupport.getOffsetDateTime(rs, "created_date");

            LocalDate txnDate = null;
            if (txnLocalDate != null) {
                txnDate = txnLocalDate;
            }
            OffsetDateTime createdDate = null;
            if (createdLocalDate != null) {
                createdDate = createdLocalDate;
            }

            final Long officeId = rs.getLong("office_id");
            final String officeName = rs.getString("office_name");
            final Long tellerId = rs.getLong("teller_id");
            final String tellerName = rs.getString("teller_name");
            final String cashierName = rs.getString("cashier_name");
            final String currencyCode = rs.getString("currency_code");

            return CashierTransactionData.instance(id, cashierId, txnType, txnAmount, txnDate, txnNote, entityType, entityId, createdDate,
                    officeId, officeName, tellerId, tellerName, cashierName, null, null, null).setCurrencyCode(currencyCode);
        }
    }

    private static final class CashierTransactionSummaryMapper implements RowMapper<CashierTransactionTypeTotalsData> {

        String cashierTxnSummarySchema() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append(" cash_txn_type, sum(txn_amount) AS txn_total FROM ");
            sqlBuilder.append(cashierTxnSummarySource());
            sqlBuilder.append("    group by cash_txn_type ");

            return sqlBuilder.toString();
        }

        /** The cash rows of one cashier, as a derived table aliased txns. Binds cashier id and currency four times. */
        String cashierTxnSummarySource() {

            final StringBuilder sqlBuilder = new StringBuilder(400);

            sqlBuilder.append(" (SELECT * FROM ");
            sqlBuilder.append(" (SELECT txn.id AS txn_id, txn.cashier_id AS cashier_id, ");
            sqlBuilder.append("  txn.txn_type AS cash_txn_type, ");
            sqlBuilder.append("  txn.txn_amount AS txn_amount, txn.txn_date AS txn_date, txn.txn_note AS txn_note, ");
            sqlBuilder.append("  txn.entity_type AS entity_type, txn.entity_id AS entity_id, txn.created_date AS created_date, ");
            sqlBuilder.append(
                    "  o.id as office_id, o.name AS office_name, t.id AS teller_id, t.name AS teller_name, s.display_name AS cashier_name ");
            sqlBuilder.append("    FROM m_cashier_transactions txn ");
            sqlBuilder.append("    left join m_cashiers c on c.id = txn.cashier_id ");
            sqlBuilder.append("    left join m_tellers t on t.id = c.teller_id ");
            sqlBuilder.append("    left join m_office o on o.id = t.office_id ");
            sqlBuilder.append("    left join m_staff s on s.id = c.staff_id ");
            sqlBuilder.append("    where txn.cashier_id = ? ");
            // Whatever its date: the row names its cashier, and a till may be settled on or after its last day
            sqlBuilder.append(" and   txn.currency_code = ? ");
            sqlBuilder.append(" ) cashier_txns ");
            sqlBuilder.append("    UNION ");
            sqlBuilder.append("    (select sav_txn.id as txn_id, c.id as cashier_id, ");
            sqlBuilder.append("    case ");
            sqlBuilder.append("        when renum.enum_value in ('deposit','withdrawal fee', 'Pay Charge', 'Annual Fee') ");
            sqlBuilder.append("            then 103 ");
            sqlBuilder.append("        when renum.enum_value in ('withdrawal', 'Waive Charge', 'Interest Posting', 'Overdraft Interest') ");
            sqlBuilder.append("            then 104 ");
            sqlBuilder.append("        else ");
            sqlBuilder.append("            105 ");
            sqlBuilder.append("    end as cash_txn_type, ");
            sqlBuilder.append("    sav_txn.amount as txn_amount, sav_txn.transaction_date as txn_date, ");
            sqlBuilder.append(
                    "    concat (renum.enum_value, ', Sav:', sav.id, '-', sav.account_no, ',Client:', cl.id, '-',cl.display_name) as txn_note, ");
            sqlBuilder.append("    'savings' as entity_type, sav.id as entity_id, sav_txn.created_date as created_date, ");
            sqlBuilder.append(
                    "    o.id as office_id, o.name as office_name, null as teller_id, null as teller_name, staff.display_name as cashier_name ");
            sqlBuilder.append("    from m_savings_account_transaction sav_txn ");
            sqlBuilder.append(
                    "    left join r_enum_value renum on sav_txn.transaction_type_enum = renum.enum_id and renum.enum_name = 'savings_transaction_type_enum' ");
            sqlBuilder.append("    left join m_savings_account sav on sav_txn.savings_account_id = sav.id ");
            sqlBuilder.append("    left join m_client cl on sav.client_id = cl.id ");
            sqlBuilder.append("    left join m_office o on cl.office_id = o.id ");
            sqlBuilder.append("    left join m_appuser user_ on sav_txn.created_by = user_.id ");
            sqlBuilder.append("    left join m_staff staff on user_.staff_id = staff.id ");
            sqlBuilder.append("    left join m_cashiers c on c.staff_id = staff.id ");
            sqlBuilder.append(" left join m_payment_detail payDetails on payDetails.id = sav_txn.payment_detail_id ");
            sqlBuilder.append(" left join m_payment_type payType on payType.id = payDetails.payment_type_id ");
            sqlBuilder.append(" left join m_account_transfer_transaction acnttrans ");
            sqlBuilder.append(" on (acnttrans.from_savings_transaction_id = sav_txn.id ");
            sqlBuilder.append(" or acnttrans.to_savings_transaction_id = sav_txn.id) ");
            sqlBuilder.append("    where sav_txn.is_reversed = false and sav_txn.is_reversal = false and c.id = ? ");
            sqlBuilder.append(" and sav.currency_code = ? ");
            sqlBuilder.append("    and sav_txn.transaction_date between c.start_date and c.end_date ");
            sqlBuilder.append("    and payType.is_cash_payment = true ");
            sqlBuilder.append("    AND acnttrans.id IS NULL  ");
            sqlBuilder.append("    ) ");
            sqlBuilder.append("    UNION ");
            sqlBuilder.append("    ( ");
            sqlBuilder.append("    select loan_txn.id as txn_id, c.id as cashier_id, ");
            sqlBuilder.append("    case ");
            sqlBuilder.append(
                    "        when renum.enum_value in ('REPAYMENT_AT_DISBURSEMENT','REPAYMENT', 'RECOVERY_REPAYMENT', 'CHARGE_PAYMENT') or loan_txn.transaction_type_enum = 28 ");
            sqlBuilder.append("            then 103 ");
            sqlBuilder.append(
                    "        when renum.enum_value in ('DISBURSEMENT', 'WAIVE_INTEREST', 'WRITEOFF', 'WAIVE_CHARGES') or loan_txn.transaction_type_enum in ("
                            + LOAN_CASH_REFUNDS + ") ");
            sqlBuilder.append("            then 104 ");
            sqlBuilder.append("        else ");
            sqlBuilder.append("            105 ");
            sqlBuilder.append("    end as cash_txn_type, ");
            sqlBuilder.append("    loan_txn.amount as txn_amount, loan_txn.transaction_date as txn_date, ");
            sqlBuilder.append("    concat (" + LOAN_TXN_NAME
                    + ", ', Loan:', loan.id, '-', loan.account_no, ',Client:', cl.id, '-',cl.display_name) as txn_note, ");
            sqlBuilder.append("    'loans' as entity_type, loan.id as entity_id, loan_txn.created_date as created_date, ");
            sqlBuilder.append(
                    "    o.id as office_id, o.name as office_name, null as teller_id, null as teller_name, staff.display_name as cashier_name ");
            sqlBuilder.append("    from m_loan_transaction loan_txn ");
            sqlBuilder.append(
                    "    left join r_enum_value renum on loan_txn.transaction_type_enum = renum.enum_id and renum.enum_name = 'loan_transaction_type_enum' ");
            sqlBuilder.append("    left join m_loan loan on loan_txn.loan_id = loan.id ");
            sqlBuilder.append("    left join m_client cl on loan.client_id = cl.id ");
            sqlBuilder.append("    left join m_office o on cl.office_id = o.id ");
            sqlBuilder.append(LOAN_TXN_USER);
            sqlBuilder.append("    left join m_staff staff on user_.staff_id = staff.id ");
            sqlBuilder.append("    left join m_cashiers c on c.staff_id = staff.id ");
            sqlBuilder.append(" left join m_payment_detail payDetails on payDetails.id = loan_txn.payment_detail_id ");
            sqlBuilder.append(" left join m_payment_type payType on payType.id = payDetails.payment_type_id ");
            sqlBuilder.append(" left join m_account_transfer_transaction acnttrans ");
            sqlBuilder.append(" on (acnttrans.from_loan_transaction_id = loan_txn.id ");
            sqlBuilder.append(" or acnttrans.to_loan_transaction_id = loan_txn.id) ");
            sqlBuilder.append("    where loan_txn.is_reversed = false and c.id = ? ");
            sqlBuilder.append(" and loan.currency_code = ? ");
            sqlBuilder.append("    and loan_txn.transaction_date between c.start_date and c.end_date ");
            sqlBuilder.append("    and payType.is_cash_payment = true ");
            sqlBuilder.append("    AND acnttrans.id IS NULL  ");
            sqlBuilder.append("    ) ");
            sqlBuilder.append("    UNION ");
            sqlBuilder.append("    ( ");
            sqlBuilder.append("    SELECT cli_txn.id AS txn_id, c.id AS cashier_id, ");
            sqlBuilder.append("    case ");
            sqlBuilder.append("        WHEN renum.enum_value IN ('PAY_CHARGE') ");
            sqlBuilder.append("            then 103 ");
            sqlBuilder.append("        WHEN renum.enum_value IN ('WAIVE_CHARGE') ");
            sqlBuilder.append("            then 104 ");
            sqlBuilder.append("        else ");
            sqlBuilder.append("            105 ");
            sqlBuilder.append("    end as cash_txn_type, ");
            sqlBuilder.append("    cli_txn.amount as txn_amount, cli_txn.transaction_date as txn_date, ");
            sqlBuilder.append(
                    "    concat (renum.enum_value, ', Client:', cl.id, '-', cl.account_no, ',Client:', cl.id, '-',cl.display_name) as txn_note, ");
            sqlBuilder.append("    'client' as entity_type, cl.id as entity_id, cli_txn.created_date as created_date, ");
            sqlBuilder.append(
                    "    o.id as office_id, o.name as office_name, null as teller_id, null as teller_name, staff.display_name as cashier_name ");
            sqlBuilder.append("    from m_client_transaction cli_txn ");
            sqlBuilder.append(
                    "    left join r_enum_value renum ON cli_txn.transaction_type_enum = renum.enum_id AND renum.enum_name = 'client_transaction_type_enum' ");
            sqlBuilder.append("    left join m_client cl ON cli_txn.client_id = cl.id ");
            sqlBuilder.append("    left join m_office o ON cl.office_id = o.id ");
            sqlBuilder.append("    left join m_appuser user_ ON cli_txn.created_by = user_.id ");
            sqlBuilder.append("    left join m_staff staff ON user_.staff_id = staff.id ");
            sqlBuilder.append("    left join m_cashiers c ON c.staff_id = staff.id ");
            sqlBuilder.append(" left join m_payment_detail payDetails on payDetails.id = cli_txn.payment_detail_id ");
            sqlBuilder.append(" left join m_payment_type payType on payType.id = payDetails.payment_type_id ");
            sqlBuilder.append("    where cli_txn.is_reversed = false AND c.id = ?    ");
            sqlBuilder.append(" and cli_txn.currency_code = ? ");
            sqlBuilder.append("    and cli_txn.transaction_date between c.start_date and c.end_date ");
            sqlBuilder.append(" and payType.is_cash_payment = true  ");
            sqlBuilder.append("    ) ");
            sqlBuilder.append("    ) txns ");

            return sqlBuilder.toString();
        }

        @Override
        public CashierTransactionTypeTotalsData mapRow(final ResultSet rs, final int rowNum) throws SQLException {

            final Integer cashierTxnType = rs.getInt("cash_txn_type");
            final BigDecimal txnTotal = rs.getBigDecimal("txn_total");

            return CashierTransactionTypeTotalsData.instance(cashierTxnType, txnTotal);
        }
    }

}
