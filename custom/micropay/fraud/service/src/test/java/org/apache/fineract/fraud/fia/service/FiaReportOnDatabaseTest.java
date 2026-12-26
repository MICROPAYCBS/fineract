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

import static org.apache.fineract.fraud.FraudDatabase.BRANCH;
import static org.apache.fineract.fraud.FraudDatabase.CHECKER;
import static org.apache.fineract.fraud.FraudDatabase.HEAD_OFFICE;
import static org.apache.fineract.fraud.FraudDatabase.MAKER;
import static org.apache.fineract.fraud.FraudDatabase.TODAY;
import static org.apache.fineract.fraud.FraudDatabase.command;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.fia.data.FiaEventData;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaReportData;
import org.apache.fineract.fraud.fia.data.FiaReportListItem;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.exception.FiaReportNotFoundException;
import org.apache.fineract.fraud.fia.goaml.FiaGoAmlSettings;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FIA reports with their real SQL, from draft to submitted: customer, transactions, history, downloads and lists. */
class FiaReportOnDatabaseTest {

    private static final String GROUNDS = "Several cash deposits just under the reporting threshold.";

    private final FraudDatabase db = new FraudDatabase();
    private final FiaReportRepository repository = new FiaReportRepository(db.jdbc());
    private final FiaTransactionReader transactions = new FiaTransactionReader(db.jdbc(), " ugx ");
    private final FiaPartyReader parties = new FiaPartyReader(db.jdbc());
    private final FiaReportReadService reader = new FiaReportReadService(repository, parties, transactions);
    private final AppUser user = mock(AppUser.class);
    private FiaReportWriteService underTest;
    private LocalDate today;
    private Long client;
    private Long savings;
    private Long cash;

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        today = DateUtils.getLocalDateOfTenant();
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(user.getId()).thenReturn(MAKER);
        underTest = new FiaReportWriteService(context, repository, new FiaReportDataValidator(new FromJsonHelper()), transactions, parties,
                new FiaGoAmlSettings("RE-1", "", "E", "STR", "LCTR", "UGX", "Micropay", "", "K", "A", "CASH", "TRANSFER", "", Map.of(),
                        Map.of(), Map.of(), Map.of(), ""),
                2);
        client = db.client("Brian Okello");
        db.jdbc().update("UPDATE m_client SET firstname = 'Brian', lastname = 'Okello', date_of_birth = '1985-11-20', gender_enum = 1, "
                + "nationality_country_id = ? WHERE id = ?", db.codeValue("COUNTRY", "Uganda"), client);
        savings = db.savings(client, "UGX");
        cash = db.paymentType("Cash", true);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aReportIsPreparedRejectedChangedApprovedAndSubmitted() {
        final Long deposit = db.savingsTransaction(savings, 1, TODAY, "19500000", cash);
        final Long id = create("\"alerts\": [{\"alertId\": 5, \"snapshot\": {\"reasons\": [{\"code\": \"STRUCTURING\", "
                + "\"detail\": \"Just under\"}]}}], \"transactions\": [{\"accountType\": \"savings\", \"transactionId\": " + deposit
                + "}]");
        underTest.submit(id, command("{\"note\": \"Please check\"}"));
        when(user.getId()).thenReturn(CHECKER);
        underTest.reject(id, command("{\"reason\": \"Say what was done\"}"));
        assertThat(reader.retrieve(id, CHECKER).rejectedReason()).isEqualTo("Say what was done");
        when(user.getId()).thenReturn(MAKER);
        underTest.update(id, command("{\"actionTaken\": \"Account under review\"}"));
        underTest.submit(id, command("{}"));
        when(user.getId()).thenReturn(CHECKER);
        assertThatThrownBy(() -> reader.export(id, "xml", CHECKER)).hasMessageContaining("written when the report is approved");
        underTest.approve(id, command("{}"));
        underTest.markSubmitted(id, command("{\"fiaReference\": \"FIA-9\", \"submittedOn\": \"" + today
                + "\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\", \"note\": \"By hand\"}"));

        final FiaReportData report = reader.retrieve(id, MAKER);
        assertThat(report.status()).isEqualTo("SUBMITTED");
        assertThat(report.reference()).isEqualTo("STR-" + today.getYear() + "-0001");
        assertThat(report.grounds()).isEqualTo(GROUNDS);
        assertThat(report.actionTaken()).isEqualTo("Account under review");
        assertThat(report.rejectedReason()).isNull();
        assertThat(report.createdBy()).isEqualTo("maker");
        assertThat(report.approvedBy()).isEqualTo("checker");
        assertThat(report.fiaReference()).isEqualTo("FIA-9");
        assertThat(report.officeName()).isEqualTo("Gulu");
        assertThat(report.workingDaysLeft()).isNull();
        assertThat(report.overdue()).isFalse();
        assertThat(report.preparedByYou()).isTrue();
        assertThat(reader.retrieve(id, CHECKER).preparedByYou()).isFalse();
        assertThat(report.xmlAvailable()).isTrue();
        assertThat(report.alerts()).singleElement().satisfies(a -> assertThat(a.snapshot()).containsKey("reasons"));
        assertThat(report.transactions()).singleElement().satisfies(t -> {
            assertThat(t.amountLocal()).isEqualByComparingTo("19500000");
            assertThat(t.cash()).isTrue();
            assertThat(t.receiptNumber()).isEqualTo("R-1");
        });
        assertThat(report.events()).extracting(FiaEventData::event).containsExactly("CREATED", "SENT_FOR_APPROVAL", "REJECTED", "UPDATED",
                "SENT_FOR_APPROVAL", "APPROVED", "SUBMITTED");
        assertThat(report.events().get(6).comment()).contains("FIA-9", "By hand");
        assertThat(reader.reportsForAlert(5L)).singleElement().satisfies(r -> assertThat(r.get("reference")).isEqualTo(report.reference()));

        final String xml = new String(reader.export(id, "xml", CHECKER).body(), StandardCharsets.UTF_8);
        assertThat(FiaReportWriteService.sha256(xml)).isEqualTo(report.payloadSha256());
        final FiaReportReadService.Export csv = reader.export(id, null, CHECKER);
        assertThat(csv.fileName()).isEqualTo(report.reference() + ".csv");
        assertThat(new String(csv.body(), StandardCharsets.UTF_8)).contains(GROUNDS, "Brian Okello", "Just under", "19500000");
        assertThat(reader.export(id, "xlsx", CHECKER).contentType()).isEqualTo(FiaReportReadService.XLSX);
        assertThat(reader.retrieve(id, MAKER).events()).filteredOn(e -> "EXPORTED".equals(e.event())).hasSize(3);
    }

    @Test
    void aReportAboutAnotherCustomerLosesTheFirstOnesTransactions() {
        final Long deposit = db.savingsTransaction(savings, 1, TODAY, "10", cash);
        final Long id = create("\"transactions\": [{\"accountType\": \"SAVINGS\", \"transactionId\": " + deposit + "}]");
        final Long other = db.client("Jane Doe");

        underTest.update(id, command("{\"clientId\": " + other + "}"));

        assertThat(reader.retrieve(id, MAKER).clientName()).isEqualTo("Jane Doe");
        assertThat(reader.retrieve(id, MAKER).transactions()).isEmpty();
        assertThatThrownBy(() -> underTest.update(id, command(
                "{\"clientId\": " + other + ", \"transactions\": [{\"accountType\": \"SAVINGS\", \"transactionId\": " + deposit + "}]}")))
                .hasMessageContaining("not on an account of the report's customer");
        assertThatThrownBy(() -> underTest.update(id, command("{\"clientId\": 9999}"))).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void linesAreExcludedAndIncludedAgain() {
        final Long deposit = db.savingsTransaction(savings, 1, TODAY, "10", cash);
        final Long id = create("\"transactions\": [{\"accountType\": \"SAVINGS\", \"transactionId\": " + deposit + "}]");
        underTest.exclude(id,
                command("{\"accountType\": \"SAVINGS\", \"transactionId\": " + deposit + ", \"excluded\": true, \"reason\": \"Salary\"}"));
        assertThat(repository.transactions(id).get(0).excludeReason()).isEqualTo("Salary");

        underTest.exclude(id, command("{\"accountType\": \"SAVINGS\", \"transactionId\": " + deposit + ", \"excluded\": false}"));

        assertThat(repository.transactions(id).get(0).excluded()).isFalse();
        assertThat(repository.transactions(id).get(0).excludeReason()).isNull();
        assertThatThrownBy(() -> underTest.exclude(id, command("{\"accountType\": \"LOAN\", \"transactionId\": 1, \"excluded\": false}")))
                .hasMessageContaining("has no loan transaction 1");
    }

    @Test
    void aDraftIsDeletedWithEverythingInItAndASubmittedNumberIsNotUsedAgain() {
        final Long first = create("\"alerts\": [{\"alertId\": 5}]");
        final Long second = create("\"alerts\": []");
        underTest.delete(first, command("{}"));
        assertThatThrownBy(() -> reader.retrieve(first, MAKER)).isInstanceOf(FiaReportNotFoundException.class);
        assertThat(reader.reportsForAlert(5L)).isEmpty();
        assertThat(repository.events(first)).isEmpty();
        assertThat(reader.retrieve(second, MAKER).reference()).endsWith("-0002");
        assertThat(repository.nextReference(FiaReportType.STR, today.getYear())).endsWith("-0003");
        assertThat(repository.nextReference(FiaReportType.LCTR, today.getYear())).endsWith("-0001");
        assertThatThrownBy(() -> underTest.delete(first, command("{}"))).isInstanceOf(FiaReportNotFoundException.class);
        assertThatThrownBy(() -> underTest.create(command("{\"clientId\": 9999}"))).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void theDueDateSkipsTheHolidaysOfTheCustomersOffice() {
        holiday(BRANCH, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 4), 200);
        holiday(BRANCH, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 7), 100);
        holiday(HEAD_OFFICE, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 8), 200);
        assertThat(underTest.dueDate(client, LocalDate.of(2026, 12, 2))).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(underTest.dueDate(null, LocalDate.of(2026, 12, 2))).isEqualTo(LocalDate.of(2026, 12, 4));
    }

    @Test
    void theWorkingDaysLeftOfALargeCashReportSkipTheHeadOfficesHolidays() {
        final LocalDate due = new FiaWorkingDays(java.util.Set.of()).plusWorkingDays(today, 3);
        final Long id = repository.insertLctr("LCTR-2026-0001", today.minusDays(1), today.minusDays(1), due, MAKER, now());
        assertThat(reader.retrieve(id, MAKER).workingDaysLeft()).isEqualTo(3);

        holiday(HEAD_OFFICE, due.minusDays(0), due, 200);

        assertThat(reader.retrieve(id, MAKER).workingDaysLeft()).isEqualTo(2);
        assertThat(repository.findLctr(today.minusDays(1)).orElseThrow().id()).isEqualTo(id);
        repository.updateLctrPeriod(id, today, due.plusDays(1), CHECKER, now());
        assertThat(repository.find(id).orElseThrow()).satisfies(r -> {
            assertThat(r.periodTo()).isEqualTo(today);
            assertThat(r.dueOn()).isEqualTo(due.plusDays(1));
            assertThat(r.version()).isEqualTo(2);
        });
    }

    @Test
    void theCustomersTransactionsAreOfferedNewestFirst() {
        final Long deposit = db.savingsTransaction(savings, 1, TODAY.minusDays(1), "10", cash);
        final Long withdrawal = db.savingsTransaction(savings, 2, TODAY, "4", db.paymentType("Transfer", false));
        db.savingsTransaction(savings, 3, TODAY, "1", cash);
        db.set("m_savings_account_transaction", db.savingsTransaction(savings, 1, TODAY, "9", cash), "is_reversed", true);
        final Long repayment = loanTransaction(client, 2, "7", "USD");

        final List<FiaTransactionData> offered = reader.candidates(client, TODAY.minusDays(5), TODAY);

        assertThat(offered).extracting(FiaTransactionData::transactionId).containsExactly(repayment, withdrawal, deposit);
        assertThat(offered).extracting(FiaTransactionData::transactionType).containsExactly("REPAYMENT", "WITHDRAWAL", "DEPOSIT");
        assertThat(offered).extracting(FiaTransactionData::direction).containsExactly("IN", "OUT", "IN");
        assertThat(offered.get(0).amountLocal()).isNull();
        assertThat(offered.get(1).cash()).isFalse();
        assertThat(reader.candidates(client, TODAY.minusDays(1), TODAY.minusDays(1))).hasSize(1);
        assertThatThrownBy(() -> reader.candidates(9999L, null, null)).isInstanceOf(ClientNotFoundException.class);
        assertThat(transactions.find("LOAN", repayment)).isPresent();
        assertThat(transactions.find("LOAN", 9999L)).isEmpty();
        assertThat(transactions.find("SHARE", deposit)).isEmpty();
    }

    @Test
    void theCashOfAPeriodIsReadForCustomersOnly() {
        final Long deposit = db.savingsTransaction(savings, 1, TODAY, "10", cash);
        db.savingsTransaction(savings, 1, TODAY, "10", db.paymentType("Transfer", false));
        db.savingsTransaction(savings, 1, TODAY.minusDays(1), "10", cash);
        final Long groupAccount = db.row("m_savings_account", Map.of("account_no", "G1", "currency_code", "UGX", "status_enum", 300));
        db.savingsTransaction(groupAccount, 1, TODAY, "10", cash);
        final Long disbursement = loanTransaction(client, 1, "50", "UGX");

        assertThat(transactions.cashBetween(TODAY, TODAY)).extracting(FiaTransactionData::transactionId).containsExactly(deposit,
                disbursement);
    }

    @Test
    void aForeignAmountUsesTheLatestActiveMidRateUpToItsDate() {
        rate("3600", TODAY.minusDays(5), "MID", "ACTIVE");
        rate("3700", TODAY.minusDays(1), "MID", "ACTIVE");
        rate("9999", TODAY.minusDays(1), "BUY", "ACTIVE");
        rate("8888", TODAY, "MID", "CANCELLED");
        rate("7777", TODAY.plusDays(1), "MID", "ACTIVE");
        assertThat(transactions.toLocal(new BigDecimal("2"), "usd", TODAY)).isEqualByComparingTo("7400");
        assertThat(transactions.toLocal(new BigDecimal("2"), "USD", TODAY.minusDays(2))).isEqualByComparingTo("7200");
        assertThat(transactions.toLocal(new BigDecimal("2"), "USD", TODAY.minusDays(9))).isNull();
        assertThat(transactions.toLocal(new BigDecimal("2"), "UGX", TODAY)).isEqualByComparingTo("2");
        assertThat(transactions.toLocal(null, "USD", TODAY)).isNull();
    }

    @Test
    void anAddressFromThePickerGoesOutWithItsDistrict() {
        final Long region = db.codeValue("STATE", "Western");
        final Map<String, Object> picked = new HashMap<>(Map.of("street", "Plot 9", "address_line_1", "Pakanyi", "address_line_2",
                "Kihaguzi", "town_village", "Kyema", "city", "Masindi", "county_district", "Buruuli", "state_province_id", region));
        address(picked);
        picked.putAll(Map.of("street", " ", "address_line_2", "Kyema", "address_line_3", "Near the school"));
        address(picked);
        picked.remove("state_province_id");
        address(picked);

        final List<FiaPartyData.Address> found = reader.party(client).addresses();

        assertThat(found).hasSize(3);
        assertThat(found.get(0))
                .isEqualTo(new FiaPartyData.Address("Home", "Plot 9", "Kyema, Kihaguzi, Buruuli", "Pakanyi", "Masindi", null, null));
        assertThat(found.get(1)).as("a parish and village of one name")
                .isEqualTo(new FiaPartyData.Address("Home", "Near the school", "Kyema, Buruuli", "Pakanyi", "Masindi", null, null));
        assertThat(found.get(2)).as("not complete, so not from the picker")
                .isEqualTo(new FiaPartyData.Address("Home", "Pakanyi", "Kyema", "Masindi", "Buruuli", null, null));
    }

    private void address(Map<String, Object> columns) {
        db.row("m_client_address", Map.of("client_id", client, "address_type_id", db.codeValue("ADDRESS_TYPE", "Home"), "is_active", true,
                "address_id", db.row("m_address", columns)));
    }

    @Test
    void thePartyIsReadFromTheCustomersRecord() {
        final Long passport = db.codeValue("Customer Identifier", "Passport");
        db.row("m_client_identifier", Map.of("client_id", client, "document_type_id", passport, "document_key", "P1", "active", 1));
        db.row("m_client_identifier", Map.of("client_id", client, "document_type_id", passport, "document_key", "OLD", "active", 0));
        final Long home = db.codeValue("ADDRESS_TYPE", "Home");
        db.row("m_client_address", Map.of("client_id", client, "address_type_id", home, "is_active", true, "address_id",
                db.row("m_address", Map.of("street", "Plot 5", "town_village", "Gulu", "country_id", db.codeValue("COUNTRY", "Kenya")))));
        db.row("m_client_address", Map.of("client_id", client, "address_type_id", home, "is_active", false, "address_id",
                db.row("m_address", Map.of("street", "Old road"))));

        final FiaPartyData person = reader.party(client);

        assertThat(person.organisation()).isFalse();
        assertThat(person.firstName()).isEqualTo("Brian");
        assertThat(person.gender()).isEqualTo("Male");
        assertThat(person.dateOfBirth()).isEqualTo("1985-11-20");
        assertThat(person.nationality()).isEqualTo("Uganda");
        assertThat(person.identifiers()).extracting(FiaPartyData.Identifier::number).containsExactly("P1");
        assertThat(person.addresses()).singleElement().satisfies(a -> {
            assertThat(a.line1()).isEqualTo("Plot 5");
            assertThat(a.city()).isEqualTo("Gulu");
            assertThat(a.country()).isEqualTo("Kenya");
        });
        assertThatThrownBy(() -> reader.party(9999L)).isInstanceOf(ClientNotFoundException.class);

        db.jdbc().update("UPDATE m_client SET legal_form_enum = 2, fullname = 'Okello Ltd', date_of_birth = '2010-05-01' WHERE id = ?",
                client);
        db.row("m_client_non_person", Map.of("client_id", client, "incorp_no", "C-77"));
        assertThat(reader.party(client)).satisfies(o -> {
            assertThat(o.organisation()).isTrue();
            assertThat(o.fullName()).isEqualTo("Okello Ltd");
            assertThat(o.incorporationNumber()).isEqualTo("C-77");
            assertThat(o.incorporationDate()).isEqualTo("2010-05-01");
            assertThat(o.dateOfBirth()).isNull();
        });
    }

    @Test
    void theListIsFilteredOrderedAndCounted() {
        final Long draft = create("\"alerts\": [{\"alertId\": 5}, {\"alertId\": 6}, {\"alertId\": 5}]");
        final Long sent = create("\"alerts\": []");
        underTest.submit(sent, command("{}"));
        final Long lctr = repository.insertLctr("LCTR-2026-0001", TODAY, TODAY, null, MAKER, now().minusDays(1));
        db.set("m_fia_report", draft, "due_on", today.minusDays(1));
        db.set("m_fia_report", sent, "due_on", today.plusDays(1));
        db.set("m_fia_report", sent, "fia_reference", "Ref-X");

        final FiaReportRepository.Page all = page(null, null, null, null, null, null);
        assertThat(all.totalFilteredRecords()).isEqualTo(3);
        assertThat(all.pageItems()).extracting(FiaReportListItem::id).containsExactly(sent, draft, lctr);
        assertThat(all.pageItems().get(1).alertCount()).isEqualTo(2);
        assertThat(all.pageItems().get(1).overdue()).isTrue();
        assertThat(all.statusCounts()).containsEntry("DRAFT", 2).containsEntry("PENDING_APPROVAL", 1).containsEntry("SUBMITTED", 0);
        assertThat(all.overdueCount()).isEqualTo(1);
        assertThat(ids(page(null, null, null, null, null, "due"))).containsExactly(draft, sent, lctr);
        assertThat(ids(page(null, null, null, null, null, "reference"))).containsExactly(sent, draft, lctr);
        assertThat(ids(page(FiaReportType.LCTR, null, null, null, null, null))).containsExactly(lctr);
        assertThat(ids(page(null, null, true, null, null, null))).containsExactly(draft);
        assertThat(ids(page(null, null, false, null, null, null))).containsExactly(sent, lctr);
        assertThat(ids(page(null, null, null, client, "OKELLO", null))).containsExactly(sent, draft);
        assertThat(ids(page(null, null, null, null, "ref-x", null))).containsExactly(sent);
        final FiaReportRepository.Page pending = page(null, List.of(FiaReportStatus.PENDING_APPROVAL), null, null, null, null);
        assertThat(ids(pending)).containsExactly(sent);
        assertThat(pending.statusCounts()).containsEntry("DRAFT", 2);
    }

    @Test
    void whatIsMissingIsNamedBeforeAReportIsSent() {
        final Long id = underTest.create(command("{\"clientId\": " + client + ", \"grounds\": \"Short\"}")).getResourceId();
        assertThatThrownBy(() -> underTest.submit(id, command("{}"))).isInstanceOf(GeneralPlatformDomainRuleException.class)
                .hasMessageContaining("the grounds for suspicion");
    }

    private Long create(String fields) {
        return underTest.create(command("{\"clientId\": " + client + ", \"grounds\": \"" + GROUNDS + "\", " + fields + "}"))
                .getResourceId();
    }

    private static LocalDateTime now() {
        return DateUtils.getAuditLocalDateTime();
    }

    private Long loanTransaction(Long owner, int type, String amount, String currency) {
        final Long loan = db.row("m_loan", Map.of("client_id", owner, "account_no", "L1", "currency_code", currency));
        return db.row("m_loan_transaction",
                Map.of("loan_id", loan, "transaction_type_enum", type, "transaction_date", TODAY, "amount", new BigDecimal(amount),
                        "is_reversed", false, "payment_detail_id", db.row("m_payment_detail", Map.of("payment_type_id", cash))));
    }

    private void holiday(Long office, LocalDate from, LocalDate to, int status) {
        final Long holiday = db.row("m_holiday", Map.of("from_date", from, "to_date", to, "status_enum", status));
        db.row("m_holiday_office", Map.of("holiday_id", holiday, "office_id", office));
    }

    private void rate(String rate, LocalDate date, String type, String status) {
        db.row("m_treasury_fx_rate", Map.of("base_currency", "UGX", "quote_currency", "USD", "rate_type", type, "status", status,
                "rate_date", date, "rate", new BigDecimal(rate)));
    }

    private FiaReportRepository.Page page(FiaReportType type, List<FiaReportStatus> statuses, Boolean overdue, Long clientId, String search,
            String order) {
        return reader.list(new FiaReportRepository.ListFilter(type, statuses, overdue, clientId, search, order, 0, 50, today));
    }

    private static List<Long> ids(FiaReportRepository.Page page) {
        return page.pageItems().stream().map(FiaReportListItem::id).toList();
    }
}
