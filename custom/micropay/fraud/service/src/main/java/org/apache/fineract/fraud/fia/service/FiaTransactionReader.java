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
package org.apache.fineract.fraud.fia.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads savings deposits and withdrawals and loan disbursements and repayments that are not reversed, to offer them for
 * a report and to copy them into one. Amounts in a foreign currency are converted to the local currency with the
 * treasury MID rate in effect on the transaction date.
 */
@Component
public class FiaTransactionReader {

    static final int SAVINGS_DEPOSIT = 1;
    static final int SAVINGS_WITHDRAWAL = 2;
    static final int LOAN_DISBURSEMENT = 1;
    static final int LOAN_REPAYMENT = 2;
    private static final int MAX_CANDIDATES = 300;

    private final JdbcTemplate jdbcTemplate;
    private final String localCurrency;

    public FiaTransactionReader(JdbcTemplate jdbcTemplate,
            @Value("${" + FiaConstants.LOCAL_CURRENCY_PROPERTY + ":UGX}") String localCurrency) {
        this.jdbcTemplate = jdbcTemplate;
        this.localCurrency = localCurrency.trim().toUpperCase(Locale.ROOT);
    }

    public String localCurrency() {
        return localCurrency;
    }

    /** The customer's transactions in the period, newest first, at most 300. */
    public List<FiaTransactionData> candidates(Long clientId, LocalDate from, LocalDate to) {
        final List<FiaTransactionData> rows = new ArrayList<>();
        rows.addAll(jdbcTemplate.query(
                SAVINGS_SELECT + " WHERE s.client_id = ? AND t.transaction_date BETWEEN ? AND ? "
                        + "AND t.transaction_type_enum IN (?, ?) AND t.is_reversed = ? ORDER BY t.transaction_date DESC, t.id DESC LIMIT ?",
                (rs, n) -> savings(rs), clientId, Date.valueOf(from), Date.valueOf(to), SAVINGS_DEPOSIT, SAVINGS_WITHDRAWAL, Boolean.FALSE,
                MAX_CANDIDATES));
        rows.addAll(jdbcTemplate.query(
                LOAN_SELECT + " WHERE l.client_id = ? AND t.transaction_date BETWEEN ? AND ? "
                        + "AND t.transaction_type_enum IN (?, ?) AND t.is_reversed = ? ORDER BY t.transaction_date DESC, t.id DESC LIMIT ?",
                (rs, n) -> loan(rs), clientId, Date.valueOf(from), Date.valueOf(to), LOAN_DISBURSEMENT, LOAN_REPAYMENT, Boolean.FALSE,
                MAX_CANDIDATES));
        rows.sort(Comparator.comparing(FiaTransactionData::transactionDate).reversed().thenComparing(FiaTransactionData::transactionId,
                Comparator.reverseOrder()));
        return rows.size() > MAX_CANDIDATES ? List.copyOf(rows.subList(0, MAX_CANDIDATES)) : rows;
    }

    /**
     * Every customer's cash transactions of a kind a report can carry in the period (payment type marked as cash, not
     * reversed), for a large cash report. Accounts of groups, which have no customer, are left out.
     */
    public List<FiaTransactionData> cashBetween(LocalDate from, LocalDate to) {
        final List<FiaTransactionData> rows = new ArrayList<>();
        rows.addAll(jdbcTemplate.query(SAVINGS_SELECT + " WHERE s.client_id IS NOT NULL AND t.transaction_date BETWEEN ? AND ? "
                + "AND t.transaction_type_enum IN (?, ?) AND t.is_reversed = ? AND pt.is_cash_payment = ? ORDER BY t.transaction_date, t.id",
                (rs, n) -> savings(rs), Date.valueOf(from), Date.valueOf(to), SAVINGS_DEPOSIT, SAVINGS_WITHDRAWAL, Boolean.FALSE,
                Boolean.TRUE));
        rows.addAll(jdbcTemplate.query(LOAN_SELECT + " WHERE l.client_id IS NOT NULL AND t.transaction_date BETWEEN ? AND ? "
                + "AND t.transaction_type_enum IN (?, ?) AND t.is_reversed = ? AND pt.is_cash_payment = ? ORDER BY t.transaction_date, t.id",
                (rs, n) -> loan(rs), Date.valueOf(from), Date.valueOf(to), LOAN_DISBURSEMENT, LOAN_REPAYMENT, Boolean.FALSE, Boolean.TRUE));
        return rows;
    }

    /**
     * One transaction of a kind a report can carry, or empty when it does not exist, is reversed or is of another kind.
     */
    public Optional<FiaTransactionData> find(String accountType, Long transactionId) {
        if (FiaTransactionData.SAVINGS.equals(accountType)) {
            return jdbcTemplate.query(SAVINGS_SELECT + " WHERE t.id = ? AND t.transaction_type_enum IN (?, ?) AND t.is_reversed = ?",
                    (rs, n) -> savings(rs), transactionId, SAVINGS_DEPOSIT, SAVINGS_WITHDRAWAL, Boolean.FALSE).stream().findFirst();
        }
        if (FiaTransactionData.LOAN.equals(accountType)) {
            return jdbcTemplate.query(LOAN_SELECT + " WHERE t.id = ? AND t.transaction_type_enum IN (?, ?) AND t.is_reversed = ?",
                    (rs, n) -> loan(rs), transactionId, LOAN_DISBURSEMENT, LOAN_REPAYMENT, Boolean.FALSE).stream().findFirst();
        }
        return Optional.empty();
    }

    private FiaTransactionData savings(ResultSet rs) throws SQLException {
        final boolean deposit = rs.getInt("transaction_type_enum") == SAVINGS_DEPOSIT;
        return row(rs, FiaTransactionData.SAVINGS, deposit ? "DEPOSIT" : "WITHDRAWAL",
                deposit ? FiaTransactionData.IN : FiaTransactionData.OUT);
    }

    private FiaTransactionData loan(ResultSet rs) throws SQLException {
        final boolean repayment = rs.getInt("transaction_type_enum") == LOAN_REPAYMENT;
        return row(rs, FiaTransactionData.LOAN, repayment ? "REPAYMENT" : "DISBURSEMENT",
                repayment ? FiaTransactionData.IN : FiaTransactionData.OUT);
    }

    private FiaTransactionData row(ResultSet rs, String accountType, String type, String direction) throws SQLException {
        final LocalDate date = rs.getDate("transaction_date").toLocalDate();
        final BigDecimal amount = rs.getBigDecimal("amount");
        final String currency = rs.getString("currency_code");
        final Object cash = rs.getObject("is_cash_payment");
        return new FiaTransactionData(accountType, rs.getLong("id"), rs.getLong("client_id"), rs.getString("account_no"), date.toString(),
                type, direction, amount, currency, toLocal(amount, currency, date), rs.getString("payment_type"),
                rs.getString("receipt_number"), yes(cash), false, null, rs.getString("client_name"), null);
    }

    /** The amount in the local currency, or null when no MID rate is in effect for the currency on the date. */
    public BigDecimal toLocal(BigDecimal amount, String currency, LocalDate date) {
        if (amount == null || currency == null || localCurrency.equalsIgnoreCase(currency)) {
            return amount;
        }
        final List<BigDecimal> rates = jdbcTemplate.queryForList("SELECT rate FROM m_treasury_fx_rate WHERE base_currency = ? "
                + "AND quote_currency = ? AND rate_type = 'MID' AND status = 'ACTIVE' AND rate_date <= ? ORDER BY rate_date DESC, id DESC "
                + "LIMIT 1", BigDecimal.class, localCurrency, currency.toUpperCase(Locale.ROOT), Date.valueOf(date));
        return rates.isEmpty() || rates.get(0) == null ? null : amount.multiply(rates.get(0)).setScale(2, RoundingMode.HALF_UP);
    }

    static boolean yes(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return value != null && ("Y".equalsIgnoreCase(value.toString()) || "true".equalsIgnoreCase(value.toString()));
    }

    private static final String SAVINGS_SELECT = "SELECT t.id, t.transaction_type_enum, t.transaction_date, t.amount, s.account_no, "
            + "s.client_id, c.display_name AS client_name, s.currency_code, pt.value AS payment_type, pt.is_cash_payment, pd.receipt_number "
            + "FROM m_savings_account_transaction t JOIN m_savings_account s ON s.id = t.savings_account_id "
            + "LEFT JOIN m_client c ON c.id = s.client_id "
            + "LEFT JOIN m_payment_detail pd ON pd.id = t.payment_detail_id LEFT JOIN m_payment_type pt ON pt.id = pd.payment_type_id";

    private static final String LOAN_SELECT = "SELECT t.id, t.transaction_type_enum, t.transaction_date, t.amount, l.account_no, "
            + "l.client_id, c.display_name AS client_name, l.currency_code, pt.value AS payment_type, pt.is_cash_payment, pd.receipt_number "
            + "FROM m_loan_transaction t JOIN m_loan l ON l.id = t.loan_id LEFT JOIN m_client c ON c.id = l.client_id "
            + "LEFT JOIN m_payment_detail pd ON pd.id = t.payment_detail_id LEFT JOIN m_payment_type pt ON pt.id = pd.payment_type_id";
}
