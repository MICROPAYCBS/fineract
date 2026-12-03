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

import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.xml.sax.SAXException;

/**
 * Writes a report in the shape of the UNODC goAML XML schema: header, reporting person, reason and action, then either
 * one transaction per included transaction (the customer's account on our side, the cash or other funds on the other
 * side) or, with no transactions, an activity naming the customer. Everything FIA-specific comes from
 * {@link FiaGoAmlSettings}; when FIA's own schema is provided, this class and those settings are the only places to
 * change.
 */
public final class FiaGoAmlWriter {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final FiaGoAmlSettings settings;

    public FiaGoAmlWriter(FiaGoAmlSettings settings) {
        this.settings = settings;
    }

    /**
     * What one report contains.
     *
     * @param reportCode
     *            STR or LCTR as FIA codes them (from the settings)
     * @param branch
     *            branch to report when the settings name none
     * @param reportingPerson
     *            the user who approved the report
     * @param indicatorReasons
     *            fraud engine reason codes of the attached alerts, mapped to FIA indicators through the settings
     * @param parties
     *            for a report about many customers (large cash), each customer by client id, and party is null; null
     *            for a report about one customer
     */
    public record Report(String reportCode, String reference, LocalDateTime submissionDate, String branch, Person reportingPerson,
            String reason, String action, FiaPartyData party, List<FiaTransactionData> transactions, Set<String> indicatorReasons,
            Map<Long, FiaPartyData> parties) {

        /** A report about one customer. */
        public Report(String reportCode, String reference, LocalDateTime submissionDate, String branch, Person reportingPerson,
                String reason, String action, FiaPartyData party, List<FiaTransactionData> transactions, Set<String> indicatorReasons) {
            this(reportCode, reference, submissionDate, branch, reportingPerson, reason, action, party, transactions, indicatorReasons,
                    null);
        }

        /** The customer a transaction belongs to. */
        FiaPartyData partyOf(FiaTransactionData t) {
            return parties == null ? party : parties.get(t.clientId());
        }

        /** The branch a transaction is reported at: the report's, else its customer's office. */
        String branchOf(FiaTransactionData t) {
            final FiaPartyData p = partyOf(t);
            return branch != null || p == null ? branch : p.officeName();
        }
    }

    public record Person(String firstName, String lastName, String email) {
    }

    /** Problems that would make FIA refuse the report, found before writing (e.g. an amount with no local value). */
    public List<String> problems(Report report) {
        final List<String> problems = new ArrayList<>();
        if (report.parties() == null && report.party() == null) {
            problems.add("The report has no customer");
        }
        for (FiaTransactionData t : included(report)) {
            if (report.parties() != null && report.partyOf(t) == null) {
                problems.add("No customer details for " + t.accountType().toLowerCase(java.util.Locale.ROOT) + " transaction "
                        + t.transactionId());
            }
            if (t.amountLocal() == null) {
                problems.add("No " + settings.localCurrency() + " value for " + t.currency() + " "
                        + t.amount().stripTrailingZeros().toPlainString() + " on " + t.transactionDate()
                        + ": record the exchange rate in Treasury first");
            }
        }
        return problems;
    }

    public String write(Report report) {
        try {
            final StringWriter out = new StringWriter();
            final XMLStreamWriter xml = XMLOutputFactory.newInstance().createXMLStreamWriter(out);
            xml.writeStartDocument("UTF-8", "1.0");
            xml.writeStartElement("report");
            element(xml, "rentity_id", settings.rentityId());
            element(xml, "rentity_branch", blank(settings.rentityBranch()) ? report.branch() : settings.rentityBranch());
            element(xml, "submission_code", settings.submissionCode());
            element(xml, "report_code", report.reportCode());
            element(xml, "entity_reference", report.reference());
            element(xml, "submission_date", DATE_TIME.format(report.submissionDate()));
            element(xml, "currency_code_local", settings.localCurrency());
            if (report.reportingPerson() != null) {
                xml.writeStartElement("reporting_person");
                element(xml, "first_name", report.reportingPerson().firstName());
                element(xml, "last_name", report.reportingPerson().lastName());
                element(xml, "email", report.reportingPerson().email());
                xml.writeEndElement();
            }
            element(xml, "reason", report.reason());
            element(xml, "action", report.action());

            final List<FiaTransactionData> transactions = included(report);
            if (transactions.isEmpty()) {
                // a large cash report with every line excluded is a nil report
                if (report.parties() == null) {
                    writeActivity(xml, report);
                }
            } else {
                for (FiaTransactionData t : transactions) {
                    writeTransaction(xml, report, t);
                }
            }

            final Set<String> indicators = new LinkedHashSet<>();
            if (!blank(settings.defaultIndicator())) {
                indicators.add(settings.defaultIndicator());
            }
            if (report.indicatorReasons() != null) {
                for (String reason : report.indicatorReasons()) {
                    final String code = FiaGoAmlSettings.lookup(settings.indicators(), reason);
                    if (code != null) {
                        indicators.add(code);
                    }
                }
            }
            if (!indicators.isEmpty()) {
                xml.writeStartElement("report_indicators");
                for (String indicator : indicators) {
                    element(xml, "indicator", indicator);
                }
                xml.writeEndElement();
            }
            xml.writeEndElement();
            xml.writeEndDocument();
            xml.close();
            return out.toString();
        } catch (XMLStreamException e) {
            throw new IllegalStateException("Could not write the goAML XML", e);
        }
    }

    /**
     * Checks the XML against FIA's schema when one is configured.
     *
     * @return the schema's complaint, or null when valid or no schema is configured
     */
    public String validate(String xml) {
        if (blank(settings.xsdPath())) {
            return null;
        }
        try {
            final SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file");
            factory.newSchema(new File(settings.xsdPath())).newValidator().validate(new StreamSource(new StringReader(xml)));
            return null;
        } catch (SAXException e) {
            return e.getMessage();
        } catch (java.io.IOException e) {
            return "The goAML schema " + settings.xsdPath() + " could not be read: " + e.getMessage();
        }
    }

    private static List<FiaTransactionData> included(Report report) {
        return report.transactions() == null ? List.of() : report.transactions().stream().filter(t -> !t.excluded()).toList();
    }

    private void writeTransaction(XMLStreamWriter xml, Report report, FiaTransactionData t) throws XMLStreamException {
        final boolean in = FiaTransactionData.IN.equals(t.direction());
        final String funds = t.cash() ? settings.fundsCodeCash() : settings.fundsCodeOther();
        final FiaPartyData party = report.partyOf(t);
        final String country = country(party);
        xml.writeStartElement("transaction");
        element(xml, "transactionnumber", t.accountType() + "-" + t.transactionId());
        element(xml, "internal_ref_number", blank(t.receiptNumber()) ? String.valueOf(t.transactionId()) : t.receiptNumber());
        element(xml, "transaction_location", report.branchOf(t));
        element(xml, "transaction_description", description(t));
        element(xml, "date_transaction", DATE_TIME.format(LocalDate.parse(t.transactionDate()).atStartOfDay()));
        element(xml, "transmode_code", t.cash() ? settings.transmodeCash() : settings.transmodeOther());
        element(xml, "amount_local", amount(t.amountLocal()));
        if (in) {
            // money from the customer (or their cash) into their account with us
            xml.writeStartElement("t_from");
            element(xml, "from_funds_code", funds);
            foreignCurrency(xml, "from_foreign_currency", t);
            writeParty(xml, "from_person", "from_entity", party);
            element(xml, "from_country", country);
            xml.writeEndElement();
            xml.writeStartElement("t_to_my_client");
            element(xml, "to_funds_code", funds);
            writeAccount(xml, "to_account", report, t);
            element(xml, "to_country", country);
            xml.writeEndElement();
        } else {
            xml.writeStartElement("t_from_my_client");
            element(xml, "from_funds_code", funds);
            foreignCurrency(xml, "from_foreign_currency", t);
            writeAccount(xml, "from_account", report, t);
            element(xml, "from_country", country);
            xml.writeEndElement();
            xml.writeStartElement("t_to");
            element(xml, "to_funds_code", funds);
            writeParty(xml, "to_person", "to_entity", party);
            element(xml, "to_country", country);
            xml.writeEndElement();
        }
        xml.writeEndElement();
    }

    private void writeActivity(XMLStreamWriter xml, Report report) throws XMLStreamException {
        xml.writeStartElement("activity");
        xml.writeStartElement("report_parties");
        xml.writeStartElement("report_party");
        writeParty(xml, "person", "entity", report.party());
        element(xml, "reason", report.reason());
        xml.writeEndElement();
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private void writeAccount(XMLStreamWriter xml, String name, Report report, FiaTransactionData t) throws XMLStreamException {
        final FiaPartyData party = report.partyOf(t);
        xml.writeStartElement(name);
        element(xml, "institution_name", settings.institutionName());
        element(xml, "institution_code", settings.institutionCode());
        element(xml, "branch", report.branchOf(t));
        element(xml, "account", t.accountNo());
        element(xml, "currency_code", t.currency());
        element(xml, "account_name", party == null ? null : party.displayName());
        element(xml, "client_number", party == null ? null : party.accountNo());
        element(xml, "personal_account_type", FiaTransactionData.LOAN.equals(t.accountType()) ? "LOAN" : "SAVINGS");
        if (party != null) {
            if (party.organisation()) {
                xml.writeStartElement("t_entity");
                writeEntityBody(xml, party);
                xml.writeEndElement();
            } else {
                xml.writeStartElement("signatory");
                element(xml, "is_primary", "true");
                xml.writeStartElement("t_person");
                writePersonBody(xml, party);
                xml.writeEndElement();
                xml.writeEndElement();
            }
        }
        xml.writeEndElement();
    }

    private void writeParty(XMLStreamWriter xml, String personElement, String entityElement, FiaPartyData party) throws XMLStreamException {
        if (party == null) {
            return;
        }
        xml.writeStartElement(party.organisation() ? entityElement : personElement);
        if (party.organisation()) {
            writeEntityBody(xml, party);
        } else {
            writePersonBody(xml, party);
        }
        xml.writeEndElement();
    }

    private void writePersonBody(XMLStreamWriter xml, FiaPartyData p) throws XMLStreamException {
        element(xml, "gender", code(settings.genders(), p.gender()));
        element(xml, "first_name", p.firstName());
        element(xml, "middle_name", p.middleName());
        element(xml, "last_name", p.lastName());
        element(xml, "birthdate", p.dateOfBirth() == null ? null : p.dateOfBirth() + "T00:00:00");
        element(xml, "nationality1", FiaCountryCodes.iso2(p.nationality(), settings.countryCodes()));
        writePhones(xml, p);
        writeAddresses(xml, p);
        element(xml, "email", p.email());
        for (FiaPartyData.Identifier id : p.identifiers()) {
            xml.writeStartElement("identification");
            element(xml, "type", code(settings.identifierTypes(), id.type()));
            element(xml, "number", id.number());
            element(xml, "issue_country", FiaCountryCodes.iso2(p.nationality(), settings.countryCodes()));
            element(xml, "comments", id.description());
            xml.writeEndElement();
        }
    }

    private void writeEntityBody(XMLStreamWriter xml, FiaPartyData p) throws XMLStreamException {
        element(xml, "name", p.displayName());
        element(xml, "incorporation_number", p.incorporationNumber());
        writePhones(xml, p);
        writeAddresses(xml, p);
        element(xml, "email", p.email());
        element(xml, "incorporation_country_code", FiaCountryCodes.iso2(p.nationality(), settings.countryCodes()));
        element(xml, "incorporation_date", p.incorporationDate() == null ? null : p.incorporationDate() + "T00:00:00");
    }

    private static void writePhones(XMLStreamWriter xml, FiaPartyData p) throws XMLStreamException {
        if (blank(p.mobileNo())) {
            return;
        }
        xml.writeStartElement("phones");
        xml.writeStartElement("phone");
        element(xml, "tph_contact_type", "PRIVATE");
        element(xml, "tph_communication_type", "MOBILE");
        element(xml, "tph_number", p.mobileNo());
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private void writeAddresses(XMLStreamWriter xml, FiaPartyData p) throws XMLStreamException {
        if (p.addresses() == null || p.addresses().isEmpty()) {
            return;
        }
        xml.writeStartElement("addresses");
        for (FiaPartyData.Address a : p.addresses()) {
            xml.writeStartElement("address");
            element(xml, "address_type", a.type());
            element(xml, "address", join(a.line1(), a.line2()));
            element(xml, "city", a.city());
            element(xml, "zip", a.postalCode());
            element(xml, "country_code", FiaCountryCodes.iso2(a.country(), settings.countryCodes()));
            element(xml, "state", a.district());
            xml.writeEndElement();
        }
        xml.writeEndElement();
    }

    private void foreignCurrency(XMLStreamWriter xml, String name, FiaTransactionData t) throws XMLStreamException {
        if (t.currency() == null || t.currency().equalsIgnoreCase(settings.localCurrency()) || t.amountLocal() == null || t.amount() == null
                || t.amount().signum() == 0) {
            return;
        }
        xml.writeStartElement(name);
        element(xml, "foreign_currency_code", t.currency());
        element(xml, "foreign_amount", amount(t.amount()));
        element(xml, "foreign_exchange_rate",
                t.amountLocal().divide(t.amount(), 6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
        xml.writeEndElement();
    }

    private String country(FiaPartyData party) {
        if (party == null) {
            return null;
        }
        for (FiaPartyData.Address a : party.addresses()) {
            final String code = FiaCountryCodes.iso2(a.country(), settings.countryCodes());
            if (code != null) {
                return code;
            }
        }
        return FiaCountryCodes.iso2(party.nationality(), settings.countryCodes());
    }

    private static String description(FiaTransactionData t) {
        final String kind = switch (t.transactionType()) {
            case "DEPOSIT" -> "Deposit to savings account ";
            case "WITHDRAWAL" -> "Withdrawal from savings account ";
            case "DISBURSEMENT" -> "Disbursement of loan ";
            case "REPAYMENT" -> "Repayment of loan ";
            default -> t.transactionType() + " on account ";
        };
        return kind + t.accountNo() + (blank(t.paymentType()) ? "" : " by " + t.paymentType());
    }

    private static String code(java.util.Map<String, String> map, String name) {
        final String code = FiaGoAmlSettings.lookup(map, name);
        return code != null ? code : name;
    }

    private static String amount(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String join(String first, String second) {
        if (blank(first)) {
            return second;
        }
        return blank(second) ? first : first + ", " + second;
    }

    private static void element(XMLStreamWriter xml, String name, String value) throws XMLStreamException {
        if (blank(value)) {
            return;
        }
        xml.writeStartElement(name);
        xml.writeCharacters(value);
        xml.writeEndElement();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
