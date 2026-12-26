/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.fraud.fia.data.FiaAlertData;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaReportData;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.junit.jupiter.api.Test;

class FiaStrExportTest {

    @Test
    void theCsvDescribesThePersonTheTransactionsAndTheAlerts() {
        final FiaPartyData person = new FiaPartyData(3L, "000000003", false, "Brian", null, "Okello", null, "1985-11-20", "Male", "Uganda",
                "+256700000000", null, "Gulu", null, null, List.of(new FiaPartyData.Identifier("National ID", "CM123", null)),
                List.of(new FiaPartyData.Address("Home", " Plot 1 ", null, "Gulu", "", null, "Uganda")));
        final String csv = FiaCsvWriter.write(report("He said \"cash, always\"", person, List.of(
                new FiaAlertData(7L,
                        Map.of("createdAt", "2026-12-01", "amount", 19500000d, "riskScore", 80.5d, "reasons",
                                List.of(Map.of("code", "STRUCTURING", "detail", "Three deposits"), Map.of("code", "NEW_ACCOUNT"),
                                        "loose"))),
                new FiaAlertData(8L, null), new FiaAlertData(9L, new HashMap<>(Map.of("reasons", "none"))))));

        assertThat(csv).contains("Suspicion formed on,2026-12-01\r\n", "Grounds for suspicion,\"He said \"\"cash, always\"\"\"\r\n",
                "Customer,Brian Okello\r\n", "Customer type,Person\r\n", "Date of birth,1985-11-20\r\n",
                "Identity document,National ID CM123\r\n", "Address,\"Plot 1, Gulu, Uganda\"\r\n");
        // a phone number is text to a spreadsheet, not a sum
        assertThat(csv).contains("Mobile,\"'+256700000000\"\r\n");
        assertThat(csv).contains("41,SAVINGS,000000011,2026-12-01,DEPOSIT,IN,-5.5,UGX,,Cash,No,,No,\r\n");
        assertThat(csv).contains("7,2026-12-01,19500000,80.5,Three deposits; NEW_ACCOUNT\r\n", "8,,,,\r\n", "9,,,,\r\n");
        assertThat(csv).doesNotContain("Period from", "Included because");
    }

    @Test
    void anOrganisationHasADateOfIncorporation() {
        final FiaPartyData organisation = new FiaPartyData(4L, "000000004", true, null, null, null, "Gulu Traders", null, null, "Uganda",
                null, null, "Gulu", "REG-1", "2015-02-01", List.of(), List.of());
        assertThat(FiaCsvWriter.write(report("Line one\nline two", organisation, List.of()))).contains("Customer,Gulu Traders\r\n",
                "Customer type,Organisation\r\n", "Incorporated on,2015-02-01\r\n", "\"Line one\nline two\"");
        assertThat(FiaCsvWriter.write(report(null, null, List.of()))).doesNotContain("Customer type");
    }

    @Test
    void whyALineIsIncluded() {
        assertThat(FiaCsvWriter.basis(null)).isNull();
        assertThat(FiaCsvWriter.basis(FiaTransactionData.BASIS_AGGREGATE)).isEqualTo("Same-day total at or above the threshold");
        assertThat(FiaCsvWriter.basis("OTHER")).isEqualTo("OTHER");
    }

    private static FiaReportData report(String grounds, FiaPartyData party, List<FiaAlertData> alerts) {
        return new FiaReportData(7L, "STR", "STR-2026-0001", "DRAFT", 3L, null, null, null, null, null, "2026-12-01", "2026-12-03", false,
                2, grounds, null, null, null, null, "maker", null, null, null, null, null, null, null, null, null, null, false, false,
                alerts, List.of(new FiaTransactionData("SAVINGS", 41L, 3L, "000000011", "2026-12-01", "DEPOSIT", "IN",
                        new BigDecimal("-5.50"), "UGX", null, "Cash", null, false, false, null)),
                List.of(), party);
    }
}
