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
package com.micropay.fineract.privacy.export;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Turns database rows into the export's JSON values: camelCase keys, ISO dates, readable enum names. */
public final class ExportFormat {

    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'");

    /**
     * Savings transaction types left out of the export: accruals (internal bookkeeping) and amount holds and releases,
     * which can show that the account is under investigation (tipping-off).
     */
    public static final Set<Integer> EXCLUDED_SAVINGS_TRANSACTION_TYPES = Set.of(10, 20, 21);

    /** Loan transaction types left out: accruals and accrual adjustments (internal bookkeeping). */
    public static final Set<Integer> EXCLUDED_LOAN_TRANSACTION_TYPES = Set.of(10, 32, 34);

    private static final Map<Integer, String> LOAN_TRANSACTION_TYPES = Map.ofEntries(Map.entry(1, "Disbursement"),
            Map.entry(2, "Repayment"), Map.entry(3, "Contra"), Map.entry(4, "Interest waiver"), Map.entry(5, "Repayment at disbursement"),
            Map.entry(6, "Write-off"), Map.entry(8, "Recovery repayment"), Map.entry(9, "Charges waiver"),
            Map.entry(12, "Transfer initiated"), Map.entry(13, "Transfer approved"), Map.entry(14, "Transfer withdrawn"),
            Map.entry(15, "Transfer rejected"), Map.entry(16, "Refund"), Map.entry(17, "Charge payment"), Map.entry(18, "Refund"),
            Map.entry(19, "Income posting"), Map.entry(20, "Credit balance refund"), Map.entry(21, "Merchant issued refund"),
            Map.entry(22, "Payout refund"), Map.entry(23, "Goodwill credit"), Map.entry(24, "Charge refund"), Map.entry(25, "Chargeback"),
            Map.entry(26, "Charge adjustment"), Map.entry(27, "Charge-off"), Map.entry(28, "Down payment"), Map.entry(29, "Re-age"),
            Map.entry(30, "Re-amortisation"), Map.entry(31, "Interest payment waiver"), Map.entry(33, "Interest refund"));

    private ExportFormat() {}

    /** snake_case to camelCase: "date_of_birth" becomes "dateOfBirth". */
    public static String camel(String column) {
        final String lower = column.toLowerCase(Locale.ROOT);
        final StringBuilder out = new StringBuilder(lower.length());
        boolean upper = false;
        for (char c : lower.toCharArray()) {
            if (c == '_') {
                upper = out.length() > 0;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }

    /** An enum constant name as words: "CLOSED_OBLIGATIONS_MET" becomes "Closed obligations met". */
    public static String humanize(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        final String words = name.trim().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** A loan transaction type for people, or "Type n" for one without a name here. */
    public static String loanTransactionType(Integer type) {
        return type == null ? null : LOAN_TRANSACTION_TYPES.getOrDefault(type, "Type " + type);
    }

    /** A value as it goes into the JSON: dates as yyyy-MM-dd, timestamps in UTC, decimals as plain strings. */
    public static Object value(Object value) {
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof LocalDate date) {
            return date.toString();
        }
        if (value instanceof Timestamp timestamp) {
            return ISO_UTC.format(timestamp.toLocalDateTime().atOffset(ZoneOffset.UTC));
        }
        if (value instanceof LocalDateTime time) {
            return ISO_UTC.format(time.atOffset(ZoneOffset.UTC));
        }
        if (value instanceof OffsetDateTime time) {
            return ISO_UTC.format(time.withOffsetSameInstant(ZoneOffset.UTC));
        }
        if (value instanceof BigDecimal number) {
            return number.stripTrailingZeros().toPlainString();
        }
        if (value instanceof Character c) {
            return String.valueOf(c);
        }
        return value;
    }

    /** A row with camelCase keys and export values; null values are kept so the shape is the same for every row. */
    public static Map<String, Object> row(Map<String, Object> raw) {
        final Map<String, Object> row = new LinkedHashMap<>();
        raw.forEach((key, val) -> row.put(camel(key), value(val)));
        return row;
    }
}
