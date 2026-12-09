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
package org.apache.fineract.organisation.teller.data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.service.Page;

public final class CashierTransactionsWithSummaryData implements Serializable {

    private final BigDecimal sumCashAllocation;
    private final BigDecimal sumInwardCash;
    private final BigDecimal sumOutwardCash;
    private final BigDecimal sumCashSettlement;
    private BigDecimal netCash;
    // Micropay: approved close-of-day shortages and overages, both already inside netCash.
    private BigDecimal sumCashShortage = BigDecimal.ZERO;
    private BigDecimal sumCashOverage = BigDecimal.ZERO;
    private final String officeName;
    private final long tellerId;
    private final String tellerName;
    private final long cashierId;
    private final String cashierName;

    private final Page<CashierTransactionData> cashierTransactions;

    // Micropay: totals for the requested transaction date range. Null when no range was requested.
    private PeriodSummary periodSummary;

    /**
     * Cash movement inside a transaction date range. The sum* fields and netCash on the parent stay cumulative.
     */
    public record PeriodSummary(LocalDate fromDate, LocalDate toDate, BigDecimal openingBalance, BigDecimal cashAllocation,
            BigDecimal inwardCash, BigDecimal outwardCash, BigDecimal cashSettlement, BigDecimal cashShortage, BigDecimal cashOverage,
            BigDecimal closingBalance) implements Serializable {

        public static PeriodSummary of(final LocalDate fromDate, final LocalDate toDate, final BigDecimal openingBalance,
                final BigDecimal cashAllocation, final BigDecimal inwardCash, final BigDecimal outwardCash, final BigDecimal cashSettlement,
                final BigDecimal cashShortage, final BigDecimal cashOverage) {
            final BigDecimal closingBalance = openingBalance.add(cashAllocation).add(inwardCash).add(cashOverage).subtract(outwardCash)
                    .subtract(cashSettlement).subtract(cashShortage);
            return new PeriodSummary(fromDate, toDate, openingBalance, cashAllocation, inwardCash, outwardCash, cashSettlement,
                    cashShortage, cashOverage, closingBalance);
        }
    }

    private CashierTransactionsWithSummaryData(final Page<CashierTransactionData> cashierTransactions, final BigDecimal sumCashAllocation,
            final BigDecimal sumInwardCash, final BigDecimal sumOutwardCash, final BigDecimal sumCashSettlement, final BigDecimal netCash,
            final String officeName, final Long tellerId, final String tellerName, final Long cashierId, final String cashierName) {
        this.cashierTransactions = cashierTransactions;
        this.sumCashAllocation = sumCashAllocation;
        this.sumInwardCash = sumInwardCash;
        this.sumOutwardCash = sumOutwardCash;
        this.sumCashSettlement = sumCashSettlement;
        this.netCash = netCash;
        this.officeName = officeName;
        this.tellerId = tellerId;
        this.tellerName = tellerName;
        this.cashierId = cashierId;
        this.cashierName = cashierName;
    }

    public static CashierTransactionsWithSummaryData instance(final Page<CashierTransactionData> cashierTransactions,
            final BigDecimal sumCashAllocation, final BigDecimal sumInwardCash, final BigDecimal sumOutwardCash,
            final BigDecimal sumCashSettlement, final String officeName, final Long tellerId, final String tellerName, final Long cashierId,
            final String cashierName) {

        final BigDecimal netCash = sumCashAllocation.add(sumInwardCash).subtract(sumOutwardCash).subtract(sumCashSettlement);
        return new CashierTransactionsWithSummaryData(cashierTransactions, sumCashAllocation, sumInwardCash, sumOutwardCash,
                sumCashSettlement, netCash, officeName, tellerId, tellerName, cashierId, cashierName);
    }

    public BigDecimal getSumCashAllocation() {
        return sumCashAllocation;
    }

    public BigDecimal getSumInwardCash() {
        return sumInwardCash;
    }

    public BigDecimal getSumOutwardCash() {
        return sumOutwardCash;
    }

    public BigDecimal getSumCashSettlement() {
        return sumCashSettlement;
    }

    public BigDecimal getNetCash() {
        return netCash;
    }

    public String getOfficeName() {
        return officeName;
    }

    public Long getTellerId() {
        return tellerId;
    }

    public String getTellerName() {
        return tellerName;
    }

    public Long getCashierId() {
        return cashierId;
    }

    public String getCashierName() {
        return cashierName;
    }

    public Page<CashierTransactionData> getCashierTransactions() {
        return cashierTransactions;
    }

    public BigDecimal getSumCashShortage() {
        return sumCashShortage;
    }

    public BigDecimal getSumCashOverage() {
        return sumCashOverage;
    }

    /** Micropay: takes approved shortages off net cash and adds approved overages to it. */
    public CashierTransactionsWithSummaryData withVariances(final BigDecimal cashShortage, final BigDecimal cashOverage) {
        this.netCash = this.netCash.add(this.sumCashShortage).subtract(this.sumCashOverage).subtract(cashShortage).add(cashOverage);
        this.sumCashShortage = cashShortage;
        this.sumCashOverage = cashOverage;
        return this;
    }

    public PeriodSummary getPeriodSummary() {
        return periodSummary;
    }

    public CashierTransactionsWithSummaryData withPeriodSummary(final PeriodSummary periodSummary) {
        this.periodSummary = periodSummary;
        return this;
    }

}
