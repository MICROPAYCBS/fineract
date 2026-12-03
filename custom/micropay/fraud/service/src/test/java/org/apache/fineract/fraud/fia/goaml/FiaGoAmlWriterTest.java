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
package org.apache.fineract.fraud.fia.goaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

class FiaGoAmlWriterTest {

    private static final FiaGoAmlSettings SETTINGS = new FiaGoAmlSettings("RE-123", "", "E", "STR", "LCTR", "UGX", "Micropay", "", "K", "A",
            "CASH", "TRANSFER", "", FiaGoAmlSettings.parseMap("National ID=NID;Passport=PASSPORT"), FiaGoAmlSettings.parseMap("Male=M"),
            FiaGoAmlSettings.parseMap("Democratic Republic of Congo=CD"), FiaGoAmlSettings.parseMap("STRUCTURING=IND-STR"), "");

    private static final FiaPartyData PERSON = new FiaPartyData(3L, "000000003", false, "Brian", "M.", "Okello", null, "1985-11-20", "Male",
            "Uganda", "+256700000000", "b@example.test", "Head Office", null, null,
            List.of(new FiaPartyData.Identifier("National ID", "CM123", null)),
            List.of(new FiaPartyData.Address("Home", "Plot 1 Kampala Road", null, "Kampala", null, null, "Uganda")));

    private static final FiaTransactionData CASH_DEPOSIT = new FiaTransactionData("SAVINGS", 41L, 3L, "000000011", "2026-12-01", "DEPOSIT",
            "IN", new BigDecimal("19500000"), "UGX", new BigDecimal("19500000"), "Cash", "R-9", true, false, null);

    private static final FiaTransactionData USD_WITHDRAWAL = new FiaTransactionData("SAVINGS", 42L, 3L, "000000012", "2026-12-02",
            "WITHDRAWAL", "OUT", new BigDecimal("1000"), "USD", new BigDecimal("3700000.00"), "Money Transfer", null, false, false, null);

    private final FiaGoAmlWriter writer = new FiaGoAmlWriter(SETTINGS);

    @Test
    void writesTheHeaderAndOneTransactionPerIncludedTransaction() throws Exception {
        final String xml = writer.write(report(List.of(CASH_DEPOSIT, USD_WITHDRAWAL)));
        final Document doc = parse(xml);

        assertEquals("RE-123", text(doc, "rentity_id"));
        assertEquals("Head Office", text(doc, "rentity_branch"));
        assertEquals("STR", text(doc, "report_code"));
        assertEquals("STR-2026-0001", text(doc, "entity_reference"));
        assertEquals("UGX", text(doc, "currency_code_local"));
        assertEquals("Several cash deposits just under the threshold", text(doc, "reason"));
        assertEquals(2, doc.getElementsByTagName("transaction").getLength());
        assertEquals("IND-STR", text(doc, "indicator"));

        // the cash deposit: funds from the customer, into their account with us
        assertEquals("K", text(doc, "from_funds_code"));
        assertEquals("19500000.00", text(doc, "amount_local"));
        assertEquals(1, doc.getElementsByTagName("t_to_my_client").getLength());
        assertEquals(1, doc.getElementsByTagName("t_from_my_client").getLength());
        assertEquals("NID", text(doc, "type"));
        assertEquals("UG", text(doc, "nationality1"));
        assertEquals("M", text(doc, "gender"));

        // the USD withdrawal carries the foreign amount and rate
        assertEquals("USD", text(doc, "foreign_currency_code"));
        assertEquals("3700", text(doc, "foreign_exchange_rate"));
        assertFalse(doc.getElementsByTagName("activity").getLength() > 0);
    }

    @Test
    void excludedTransactionsAreLeftOutAndNoTransactionsMeansAnActivity() throws Exception {
        final FiaTransactionData excluded = new FiaTransactionData("SAVINGS", 43L, 3L, "000000011", "2026-12-01", "DEPOSIT", "IN",
                BigDecimal.TEN, "UGX", BigDecimal.TEN, "Cash", null, true, true, "Duplicate");
        final Document doc = parse(writer.write(report(List.of(excluded))));
        assertEquals(0, doc.getElementsByTagName("transaction").getLength());
        assertEquals(1, doc.getElementsByTagName("report_party").getLength());
        assertEquals("Okello", ((org.w3c.dom.Element) doc.getElementsByTagName("report_party").item(0)).getElementsByTagName("last_name")
                .item(0).getTextContent());
    }

    @Test
    void escapesText() throws Exception {
        final FiaGoAmlWriter.Report report = new FiaGoAmlWriter.Report("STR", "STR-2026-0002", LocalDateTime.of(2026, 12, 3, 9, 0),
                "Head Office", null, "Cash <over> limit & \"split\"", null, PERSON, List.of(), Set.of());
        assertEquals("Cash <over> limit & \"split\"", text(parse(writer.write(report)), "reason"));
    }

    @Test
    void aForeignAmountWithNoRateIsAProblem() {
        final FiaTransactionData noRate = new FiaTransactionData("SAVINGS", 44L, 3L, "000000012", "2026-12-02", "DEPOSIT", "IN",
                BigDecimal.ONE, "EUR", null, null, null, false, false, null);
        assertEquals(1, writer.problems(report(List.of(noRate))).size());
        assertTrue(writer.problems(report(List.of(CASH_DEPOSIT))).isEmpty());
    }

    @Test
    void noSchemaConfiguredMeansNoCheck() {
        assertNull(writer.validate("<report/>"));
    }

    @Test
    void countryNames() {
        assertEquals("UG", FiaCountryCodes.iso2("Uganda", SETTINGS.countryCodes()));
        assertEquals("CD", FiaCountryCodes.iso2("Democratic Republic of Congo", SETTINGS.countryCodes()));
        assertEquals("KE", FiaCountryCodes.iso2("ke", SETTINGS.countryCodes()));
        assertNull(FiaCountryCodes.iso2("Atlantis", SETTINGS.countryCodes()));
    }

    private static FiaGoAmlWriter.Report report(List<FiaTransactionData> transactions) {
        return new FiaGoAmlWriter.Report("STR", "STR-2026-0001", LocalDateTime.of(2026, 12, 3, 9, 0), "Head Office",
                new FiaGoAmlWriter.Person("Mary", "Approver", "mlro@example.test"), "Several cash deposits just under the threshold",
                "Account under enhanced monitoring", PERSON, transactions, Set.of("STRUCTURING", "NEW_ACCOUNT"));
    }

    private static Document parse(String xml) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private static String text(Document doc, String tag) {
        return doc.getElementsByTagName(tag).item(0).getTextContent();
    }
}
