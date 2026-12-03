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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.fineract.fraud.fia.data.FiaAlertData;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaReportData;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;

/**
 * A report as CSV, for review or as a fallback when the goAML portal cannot take the XML: the report and customer as
 * field-value rows, then the transactions and the alerts as tables.
 */
public final class FiaCsvWriter {

    private FiaCsvWriter() {}

    public static String write(FiaReportData report) {
        final StringBuilder out = new StringBuilder();
        row(out, "Field", "Value");
        row(out, "Reference", report.reference());
        row(out, "Report type", report.reportType());
        row(out, "Status", report.status());
        final boolean lctr = FiaReportType.LCTR.name().equals(report.reportType());
        if (lctr) {
            row(out, "Period from", report.periodFrom());
            row(out, "Period to", report.periodTo());
        } else {
            row(out, "Suspicion formed on", report.suspicionFormedOn());
        }
        row(out, "Due on", report.dueOn());
        row(out, "FIA reference", report.fiaReference());
        row(out, "Submitted on", report.submittedOn());
        row(out, "Prepared by", report.createdBy());
        row(out, "Approved by", report.approvedBy());
        row(out, "Approved on", report.approvedOn());
        row(out, "XML SHA-256", report.payloadSha256());
        if (!lctr) {
            row(out, "Grounds for suspicion", report.grounds());
            row(out, "Action taken", report.actionTaken());
        }
        final FiaPartyData party = report.party();
        if (party != null) {
            row(out, "Customer", party.displayName());
            row(out, "Customer number", party.accountNo());
            row(out, "Customer type", party.organisation() ? "Organisation" : "Person");
            row(out, party.organisation() ? "Incorporated on" : "Date of birth",
                    party.organisation() ? party.incorporationDate() : party.dateOfBirth());
            row(out, "Gender", party.gender());
            row(out, "Nationality", party.nationality());
            row(out, "Mobile", party.mobileNo());
            row(out, "Email", party.email());
            row(out, "Branch", party.officeName());
            for (FiaPartyData.Identifier id : party.identifiers()) {
                row(out, "Identity document", id.type() + " " + id.number());
            }
            for (FiaPartyData.Address a : party.addresses()) {
                row(out, "Address", String.join(", ", List.of(nz(a.line1()), nz(a.line2()), nz(a.city()), nz(a.district()), nz(a.country()))
                        .stream().filter(s -> !s.isEmpty()).toList()));
            }
        }
        out.append("\r\n");
        final List<String> header = new ArrayList<>(List.of("Transaction", "Account type", "Account", "Date", "Type", "Direction", "Amount",
                "Currency", "Amount (local)", "Payment type", "Cash", "Receipt", "Excluded", "Exclusion reason"));
        if (lctr) {
            header.addAll(1, List.of("Customer number", "Customer"));
            header.add("Included because");
        }
        row(out, header.toArray(String[]::new));
        for (FiaTransactionData t : report.transactions()) {
            final List<String> cells = new ArrayList<>(Arrays.asList(String.valueOf(t.transactionId()), t.accountType(), t.accountNo(),
                    t.transactionDate(), t.transactionType(), t.direction(), plain(t.amount()), t.currency(), plain(t.amountLocal()),
                    t.paymentType(), t.cash() ? "Yes" : "No", t.receiptNumber(), t.excluded() ? "Yes" : "No", t.excludeReason()));
            if (lctr) {
                cells.addAll(1, Arrays.asList(String.valueOf(t.clientId()), t.clientName()));
                cells.add(basis(t.basis()));
            }
            row(out, cells.toArray(String[]::new));
        }
        if (lctr) {
            return out.toString();
        }
        out.append("\r\n");
        row(out, "Alert", "Raised", "Amount", "Score", "Reasons");
        for (FiaAlertData alert : report.alerts()) {
            final Map<String, Object> s = alert.snapshot() == null ? Map.of() : alert.snapshot();
            row(out, String.valueOf(alert.alertId()), str(s.get("createdAt")), str(s.get("amount")), str(s.get("riskScore")), reasons(s));
        }
        return out.toString();
    }

    /** Why a large cash report includes a line, in words. */
    public static String basis(String basis) {
        if (basis == null) {
            return null;
        }
        return switch (basis) {
            case FiaTransactionData.BASIS_SINGLE -> "At or above the threshold";
            case FiaTransactionData.BASIS_AGGREGATE -> "Same-day total at or above the threshold";
            case FiaTransactionData.BASIS_NO_RATE -> "No exchange rate: review";
            default -> basis;
        };
    }

    private static String reasons(Map<String, Object> snapshot) {
        if (!(snapshot.get("reasons") instanceof List<?> reasons)) {
            return "";
        }
        final StringBuilder text = new StringBuilder();
        for (Object reason : reasons) {
            if (reason instanceof Map<?, ?> map) {
                if (!text.isEmpty()) {
                    text.append("; ");
                }
                text.append(map.get("detail") != null ? map.get("detail") : map.get("code"));
            }
        }
        return text.toString();
    }

    private static void row(StringBuilder out, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(cell(cells[i]));
        }
        out.append("\r\n");
    }

    /** Quotes a cell, and defuses values a spreadsheet would run as a formula. */
    static String cell(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+(\\.\\d+)?")) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r") || !v.equals(value)) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private static String str(Object value) {
        return value == null ? null : value instanceof Double d && d == Math.rint(d) ? String.valueOf(d.longValue()) : value.toString();
    }

    private static String nz(String value) {
        return value == null ? "" : value.trim();
    }
}
