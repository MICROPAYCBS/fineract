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
package org.apache.fineract.fraud.fia.data;

import java.math.BigDecimal;

/**
 * A savings or loan transaction as included in a report (or offered for one).
 *
 * @param accountType
 *            SAVINGS or LOAN
 * @param transactionType
 *            DEPOSIT, WITHDRAWAL, DISBURSEMENT or REPAYMENT
 * @param direction
 *            IN when money comes to the institution from the customer (deposit, repayment), OUT otherwise
 * @param transactionDate
 *            ISO date
 * @param amountLocal
 *            the amount in the local currency; null when the currency is foreign and no exchange rate was found
 * @param clientName
 *            the customer's display name, given in large cash reports, which cover many customers
 * @param basis
 *            why a large cash report includes the line: SINGLE, AGGREGATE or NO_RATE (see {@link #BASIS_SINGLE}); null
 *            in a suspicious transaction report
 */
public record FiaTransactionData(String accountType, Long transactionId, Long clientId, String accountNo, String transactionDate,
        String transactionType, String direction, BigDecimal amount, String currency, BigDecimal amountLocal, String paymentType,
        String receiptNumber, boolean cash, boolean excluded, String excludeReason, String clientName, String basis) {

    public static final String SAVINGS = "SAVINGS";
    public static final String LOAN = "LOAN";
    public static final String IN = "IN";
    public static final String OUT = "OUT";

    /** The transaction alone reaches the large cash threshold. */
    public static final String BASIS_SINGLE = "SINGLE";
    /** The customer's cash in the same direction that day reaches the threshold together. */
    public static final String BASIS_AGGREGATE = "AGGREGATE";
    /** Foreign currency with no exchange rate: cannot tell, so included for review. */
    public static final String BASIS_NO_RATE = "NO_RATE";

    /** A line of a suspicious transaction report, with no customer name or large cash basis. */
    public FiaTransactionData(String accountType, Long transactionId, Long clientId, String accountNo, String transactionDate,
            String transactionType, String direction, BigDecimal amount, String currency, BigDecimal amountLocal, String paymentType,
            String receiptNumber, boolean cash, boolean excluded, String excludeReason) {
        this(accountType, transactionId, clientId, accountNo, transactionDate, transactionType, direction, amount, currency, amountLocal,
                paymentType, receiptNumber, cash, excluded, excludeReason, null, null);
    }

    public FiaTransactionData withAmountLocal(BigDecimal local) {
        return new FiaTransactionData(accountType, transactionId, clientId, accountNo, transactionDate, transactionType, direction, amount,
                currency, local, paymentType, receiptNumber, cash, excluded, excludeReason, clientName, basis);
    }

    public FiaTransactionData withExclusion(boolean exclude, String reason) {
        return new FiaTransactionData(accountType, transactionId, clientId, accountNo, transactionDate, transactionType, direction, amount,
                currency, amountLocal, paymentType, receiptNumber, cash, exclude, exclude ? reason : null, clientName, basis);
    }

    public FiaTransactionData withBasis(String newBasis) {
        return new FiaTransactionData(accountType, transactionId, clientId, accountNo, transactionDate, transactionType, direction, amount,
                currency, amountLocal, paymentType, receiptNumber, cash, excluded, excludeReason, clientName, newBasis);
    }

    /** The key of the line within a report. */
    public String key() {
        return accountType + ":" + transactionId;
    }
}
