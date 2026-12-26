/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.goaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
    void aLoanOfAnOrganisationNamesTheOrganisation() throws Exception {
        final FiaPartyData organisation = new FiaPartyData(4L, "000000004", true, null, null, null, "Gulu Traders", null, null, "Kenya",
                null, "t@example.test", "Gulu", "REG-1", "2015-02-01", List.of(),
                List.of(new FiaPartyData.Address("Office", null, "Plot 2", null, "Gulu", null, "Atlantis")));
        final FiaTransactionData disbursement = new FiaTransactionData("LOAN", 51L, 4L, "L-1", "2026-12-02", "DISBURSEMENT", "OUT",
                new BigDecimal("900"), "UGX", new BigDecimal("900"), null, null, false, false, null);
        final FiaTransactionData repayment = new FiaTransactionData("LOAN", 52L, 4L, "L-1", "2026-12-03", "REPAYMENT", "IN",
                new BigDecimal("90"), "UGX", new BigDecimal("90"), "Cash", null, true, false, null);
        final FiaTransactionData other = new FiaTransactionData("SAVINGS", 53L, 4L, "S-1", "2026-12-03", "FEE", "OUT", BigDecimal.ZERO,
                "USD", BigDecimal.ZERO, null, null, false, false, null);
        final Document doc = parse(writer.write(new FiaGoAmlWriter.Report("LCTR", "LCTR-1", LocalDateTime.of(2026, 12, 3, 9, 0), null, null,
                null, null, null, List.of(disbursement, repayment, other), null, Map.of(4L, organisation))));

        assertEquals(3, doc.getElementsByTagName("t_entity").getLength());
        assertEquals("Gulu Traders", text(doc, "name"));
        assertEquals("2015-02-01T00:00:00", text(doc, "incorporation_date"));
        assertEquals("LOAN", text(doc, "personal_account_type"));
        // the branch is the customer's office, and the country their nationality when no address has a known one
        assertEquals("Gulu", text(doc, "transaction_location"));
        assertEquals("KE", text(doc, "from_country"));
        assertEquals("Plot 2", doc.getElementsByTagName("address").item(1).getTextContent());
        assertEquals("Disbursement of loan L-1", text(doc, "transaction_description"));
        assertEquals("Repayment of loan L-1 by Cash", doc.getElementsByTagName("transaction_description").item(1).getTextContent());
        assertEquals("FEE on account S-1", doc.getElementsByTagName("transaction_description").item(2).getTextContent());
        assertEquals(0, doc.getElementsByTagName("foreign_currency_code").getLength());
        assertEquals(0, doc.getElementsByTagName("report_indicators").getLength());
        assertEquals(0, doc.getElementsByTagName("phones").getLength());
    }

    @Test
    void aLargeCashReportWithEveryLineLeftOutIsANilReport() throws Exception {
        final Document doc = parse(writer.write(new FiaGoAmlWriter.Report("LCTR", "LCTR-1", LocalDateTime.of(2026, 12, 3, 9, 0), null, null,
                null, null, null, null, null, Map.of())));
        assertEquals(0, doc.getElementsByTagName("activity").getLength());
        assertEquals(0, doc.getElementsByTagName("transaction").getLength());
    }

    @Test
    void aCustomerThatIsMissingIsAProblemAndIsNotMadeUp() throws Exception {
        final FiaGoAmlWriter.Report many = new FiaGoAmlWriter.Report("LCTR", "LCTR-1", LocalDateTime.of(2026, 12, 3, 9, 0), null, null,
                null, null, null, List.of(CASH_DEPOSIT), Set.of(), Map.of());
        assertEquals(List.of("No customer details for savings transaction 41"), writer.problems(many));
        final Document doc = parse(writer.write(many));
        assertEquals(0, doc.getElementsByTagName("from_person").getLength());
        assertEquals(0, doc.getElementsByTagName("signatory").getLength());

        final FiaGoAmlWriter.Report one = new FiaGoAmlWriter.Report("STR", "STR-1", LocalDateTime.of(2026, 12, 3, 9, 0), null, null, null,
                null, null, List.of(), Set.of());
        assertEquals(List.of("The report has no customer"), writer.problems(one));
    }

    @Test
    void ourOwnBranchAndIndicatorAreUsedWhenSet() throws Exception {
        final FiaGoAmlSettings settings = new FiaGoAmlSettings("RE-123", "HQ", "E", "STR", "LCTR", "UGX", "Micropay", "", "K", "A", "CASH",
                "TRANSFER", "IND-0", Map.of(), Map.of(), Map.of(), Map.of(), "");
        final Document doc = parse(new FiaGoAmlWriter(settings).write(report(List.of(CASH_DEPOSIT))));
        assertEquals("HQ", text(doc, "rentity_branch"));
        assertEquals("IND-0", text(doc, "indicator"));
        // with no code set, our own names are sent
        assertEquals("Male", text(doc, "gender"));
        assertEquals("National ID", text(doc, "type"));
    }

    @Test
    void theReportIsCheckedAgainstTheSchema(@TempDir Path folder) throws IOException {
        final Path schema = folder.resolve("goaml.xsd");
        Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"><xs:element name=\"report\"><xs:complexType>"
                + "<xs:sequence><xs:element name=\"rentity_id\" type=\"xs:string\"/></xs:sequence></xs:complexType></xs:element></xs:schema>");
        final FiaGoAmlWriter checked = new FiaGoAmlWriter(withSchema(schema.toString()));
        assertNull(checked.validate("<report><rentity_id>1</rentity_id></report>"));
        assertTrue(checked.validate("<report/>").contains("rentity_id"));
        // a schema that is not there refuses the report; it does not let it through
        assertFalse(new FiaGoAmlWriter(withSchema(folder.resolve("missing.xsd").toString())).validate("<report/>").isBlank());
    }

    private static FiaGoAmlSettings withSchema(String path) {
        return new FiaGoAmlSettings("RE-123", "", "E", "STR", "LCTR", "UGX", "Micropay", "", "K", "A", "CASH", "TRANSFER", "", Map.of(),
                Map.of(), Map.of(), Map.of(), path);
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
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(Reader.of(xml)));
    }

    private static String text(Document doc, String tag) {
        return doc.getElementsByTagName(tag).item(0).getTextContent();
    }
}
