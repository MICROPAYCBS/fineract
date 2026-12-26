/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.erasure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.privacy.erasure.ClientErasureService.ErasureNotFoundException;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacySettings;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.contentstore.data.ContentStoreType;
import org.apache.fineract.infrastructure.contentstore.service.ContentStoreService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** The whole erasure on an in-memory database with the rules of the real one, and a small stand-in fraud engine. */
class ErasureDatabaseTest {

    private static final long JANE = 20L;

    private final JdbcTemplate db = database();
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final AppUser user = mock(AppUser.class);
    private final Office office = mock(Office.class);
    private final PrivacyAccessLogService accessLog = mock(PrivacyAccessLogService.class);
    private final ContentStoreService files = mock(ContentStoreService.class);
    private final List<String> asked = new ArrayList<>();
    private HttpServer engine;
    private int engineStatus = 200;
    private String engineAnswer = "{}";

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        when(this.context.authenticatedUser()).thenReturn(this.user);
        when(this.user.getId()).thenReturn(7L);
        when(this.user.getOffice()).thenReturn(this.office);
        when(this.office.getHierarchy()).thenReturn(".");
        when(this.files.getType()).thenReturn(ContentStoreType.FILE_SYSTEM);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        if (this.engine != null) {
            this.engine.stop(0);
        }
    }

    // ---- what blocks an erasure

    @Test
    void aClosedCustomerWhoseRetentionEndedCanBeErased() {
        assertThat(blocks(JANE)).isEmpty();
        assertThat(blocks(22)).as("one day short of ten years").containsExactly("RETENTION");
        assertThat(blocks(21)).containsExactly("NOT_CLOSED");
        this.db.update("UPDATE m_client SET closedon_date = NULL WHERE id = 20");
        assertThat(blocks(JANE)).containsExactly("RETENTION");
        assertThrows(ClientNotFoundException.class, () -> blocks().client(99L));
    }

    @Test
    void theRetentionYearsAreASetting() {
        assertEquals(10, blocks().retentionYears());
        this.db.update("INSERT INTO c_configuration (name, value, enabled) VALUES ('privacy-retention-years', 12, FALSE)");
        assertEquals(10, blocks().retentionYears());
        this.db.update("UPDATE c_configuration SET enabled = TRUE");
        assertEquals(12, blocks().retentionYears());
        assertThat(blocks(JANE)).containsExactly("RETENTION");
        this.db.update("UPDATE c_configuration SET value = -1");
        assertEquals(0, blocks().retentionYears());
        this.db.update("UPDATE c_configuration SET value = NULL");
        assertEquals(10, blocks().retentionYears());
    }

    @Test
    void everythingThatIsStillOpenBlocks() {
        this.db.update(
                "INSERT INTO m_savings_account (id, account_no, client_id, status_enum) VALUES (1, 'S1', 20, 600), (2, 'S2', 20, 300)");
        this.db.update("INSERT INTO m_loan (id, account_no, client_id, loan_status_id) VALUES (1, 'L1', 20, 601), (2, 'L2', 20, 300),"
                + " (3, 'L3', 21, 300), (4, 'L4', 21, 600), (5, 'L5', 21, 300)");
        this.db.update("INSERT INTO m_share_account (account_no, client_id, status_enum) VALUES ('H1', 20, 600), ('H2', 20, 300)");
        this.db.update("INSERT INTO m_guarantor (loan_id, type_enum, entity_id, is_active) VALUES (3, 1, 20, TRUE), (4, 1, 20, TRUE),"
                + " (5, 1, 20, FALSE), (5, 2, 20, TRUE)");
        this.db.update("INSERT INTO m_fraud_hold (status, entity_type, entity_id) VALUES ('ACTIVE', 'LOAN', 2)");
        this.db.update("INSERT INTO m_client_blacklist (client_id, customer_name, status) VALUES (20, 'Jane', 'ACTIVE')");
        this.db.update("INSERT INTO m_portfolio_command_source (status, client_id, savings_account_id) VALUES (2, 20, NULL), (2, NULL, 2),"
                + " (1, 20, NULL)");
        this.db.update("INSERT INTO m_privacy_legal_hold (client_id, reason, placed_by, placed_on_utc) VALUES (20, 'Court case', 7,"
                + " '2026-01-01 00:00:00')");
        this.db.update("INSERT INTO m_client_fraud_signal VALUES (20, 1, 2)");
        final List<ErasureBlock> found = blocks().blocks(blocks().client(JANE), true);
        assertThat(found).extracting(ErasureBlock::code).containsExactly("OPEN_ACCOUNTS", "GUARANTOR", "FRAUD_HOLD", "BLACKLIST",
                "OPEN_ALERTS", "PENDING_APPROVALS", "LEGAL_HOLD");
        assertThat(found.get(0).message()).contains("savings or deposit S2, loan L2, shares H2").doesNotContain("S1");
        assertThat(found.get(1).message()).contains("1 loan that is not closed: L3.");
        assertThat(found.get(4).message()).contains("3 fraud alerts");
        assertThat(found.get(5).message()).contains("2 changes").contains("are waiting");
        assertThat(blocks().blocksWithoutEngine(List.of(blocks().client(JANE))).get(JANE)).hasSize(7);
        this.db.update("UPDATE m_client_blacklist SET status = 'REMOVED'");
        this.db.update("UPDATE m_privacy_legal_hold SET released_on_utc = '2026-02-01 00:00:00'");
        assertThat(blocks(JANE)).doesNotContain("BLACKLIST", "LEGAL_HOLD");
    }

    @Test
    void reportsToTheAuthorityAreKept() {
        this.db.update(
                "INSERT INTO m_fia_report (id, reference, client_id, submitted_on, created_on_utc) VALUES (1, 'R1', 20, '2016-12-15',"
                        + " '2016-12-01 00:00:00'), (2, 'R2', 20, NULL, '2016-12-16 10:00:00'), (3, 'R3', 21, '2020-01-01', '2020-01-01 00:00:00')");
        assertThat(only().message()).contains("An FIA report names").contains("(R2)").contains("until 16 December 2026");
        this.db.update("INSERT INTO m_fia_report_transaction (report_id, client_id) VALUES (3, 20)");
        assertThat(only().message()).contains("2 FIA reports name").contains("R2, R3").contains("until 1 January 2030");
    }

    @Test
    void openAlertsAreAskedOfTheEngine() throws Exception {
        startEngine();
        this.engineAnswer = "{\"openAlerts\":1,\"openWatchlistAlerts\":1}";
        assertThat(blocks(JANE)).containsExactly("OPEN_ALERTS");
        assertEquals("GET /api/v1/privacy/clients/20/alerts?tenantId=default key", this.asked.get(0));
        this.engineAnswer = "{}";
        assertThat(blocks(JANE)).isEmpty();
        this.engineStatus = 500;
        assertThat(only().message()).contains("The fraud engine answered 500").contains("Try again later");
        this.engineStatus = 200;
        this.engineAnswer = "not json";
        assertThat(only().message()).contains("could not be reached");
        assertEquals("The fraud engine address is not valid.",
                assertThrows(FraudEngineClient.EngineUnavailableException.class, () -> client("http://bad host").openAlerts(1L))
                        .getMessage());
        assertThrows(FraudEngineClient.EngineUnavailableException.class, () -> client("").scrub(1L));
    }

    // ---- request, approve, retry

    @Test
    void theWholeErasure() throws Exception {
        startEngine();
        personalData();
        final Long id = service().request(JANE, command("{\"reason\":\"Asked by the customer\"}")).getResourceId();
        assertThrows(GeneralPlatformDomainRuleException.class, () -> service().request(JANE, command("{\"reason\":\"again\"}")));
        when(this.user.getId()).thenReturn(8L);
        service().approve(id, command("{}"));

        assertThat(this.db.queryForMap("SELECT * FROM m_client WHERE id = 20")).containsEntry("firstname", "Erased")
                .containsEntry("lastname", "client 20").containsEntry("display_name", "Erased client 20").containsEntry("fullname", null)
                .containsEntry("mobile_no", null).containsEntry("email_address", null).containsEntry("date_of_birth", null)
                .containsEntry("image_id", null).containsEntry("tax_identification_number", null).containsEntry("account_no", "0020");
        for (String table : List.of("m_image", "m_client_identifier", "m_client_address", "m_client_contact", "m_family_members",
                "m_client_other_bank_account")) {
            assertEquals(0, count(table), table);
        }
        assertEquals(1, count("m_address"), "an address shared with another customer stays");
        assertThat(this.db.queryForMap("SELECT email_address, email_subject, message FROM scheduled_email_messages_outbound").values())
                .containsOnly("[Erased]");
        assertThat(this.db.queryForList("SELECT note FROM m_note ORDER BY id", String.class)).containsExactly("[Erased]", "[Erased]",
                "keep");
        assertEquals("Erased", this.db.queryForObject("SELECT ubo_name FROM m_client_ubo", String.class));
        assertThat(this.db.queryForMap("SELECT phone, colour FROM dt_extra")).containsEntry("phone", null).containsEntry("colour", "red");
        verify(this.files).delete("docs/photo.jpg");
        verify(this.files, atLeast(0)).getType();
        verifyNoMoreInteractions(this.files);
        assertThat(this.db.queryForList(
                "SELECT id FROM m_document WHERE parent_entity_type = 'clients' AND parent_entity_id = 20 ORDER BY id", Long.class))
                .as("documents are kept, the ID scan now with the customer").containsExactly(1L, 2L, 3L);
        assertEquals(1L, this.db.queryForObject("SELECT evidence_document_id FROM m_client_consent", Long.class));
        assertNull(this.db.queryForObject("SELECT notes FROM m_client_consent", String.class));

        final Map<String, Object> evidence = service().erasure(id);
        assertThat(evidence.get("erased").toString()).contains("\"documentsKept\":3", "\"filesNotDeleted\":0", "\"photo\":1",
                "\"datatableColumns\":1", "\"emailMessages\":1");
        assertThat(evidence).containsEntry("status", "ERASED").containsEntry("approvedBy", "peter").containsEntry("requestedBy", "grace");
        assertThat(blocks(JANE)).containsExactly("ERASED");

        this.engineStatus = 503;
        assertFalse(service().scrubInEngine(id));
        assertThat(this.db.queryForObject("SELECT engine_scrub_error FROM m_privacy_erasure", String.class)).contains("503");
        this.engineStatus = 200;
        assertTrue(service().scrubInEngine(id));
        assertFalse(service().scrubInEngine(id), "once is enough");
        assertThat(this.asked).contains("POST /api/v1/privacy/clients/20/scrub?tenantId=default key");
    }

    @Test
    void aCompanyKeepsItsKindOfName() {
        this.db.update("UPDATE m_client SET fullname = 'Doe Traders Ltd', firstname = NULL, lastname = NULL WHERE id = 20");
        final Map<String, Object> erased = anonymiser().anonymise(JANE);
        assertThat(erased).containsEntry("documentsKept", 0L).containsEntry("photo", 0).containsEntry("filesNotDeleted", 0);
        assertThat(this.db.queryForMap("SELECT firstname, lastname, fullname FROM m_client WHERE id = 20")).containsEntry("firstname", null)
                .containsEntry("lastname", null).containsEntry("fullname", "Erased client 20");
        this.db.execute("DROP TABLE m_client_ubo");
        assertThat(anonymiser().anonymise(JANE)).as("an installation without the table").containsEntry("beneficialOwners", 0);
    }

    @Test
    void theNightlyJobQueuesAndRetriesButNeverErases() throws Exception {
        startEngine();
        this.db.update("INSERT INTO m_privacy_erasure (client_id, status, queued_on_utc, engine_scrub_status) VALUES (21, 'ERASED',"
                + " '2026-01-01 00:00:00', 'PENDING')");
        assertEquals(new ClientErasureService.RunSummary(1, 1, 0), service().runRetention());
        assertEquals(new ClientErasureService.RunSummary(0, 0, 0), service().runRetention(), "not queued twice");
        assertEquals("Jane Doe", this.db.queryForObject("SELECT display_name FROM m_client WHERE id = 20", String.class));
        this.db.update("UPDATE m_privacy_erasure SET engine_scrub_status = 'PENDING' WHERE client_id = 21");
        this.engineStatus = 500;
        assertEquals(1, service().runRetention().scrubFailed());

        final Long queued = this.db.queryForObject("SELECT id FROM m_privacy_erasure WHERE client_id = 20", Long.class);
        this.engineStatus = 200;
        assertEquals(queued, service().request(JANE, command("{\"reason\":\"Retention ended\"}")).getResourceId(),
                "takes over the queued one");
    }

    // ---- data linked to the customer, and the audit trail

    @Test
    void whatStaffTypedElsewhereIsClearedAndTheCodesStay() {
        linkedData();
        final Map<String, Object> erased = linked().erase(JANE);
        assertThat(erased).containsEntry("paymentDetails", 5).containsEntry("accountExternalIds", 4).containsEntry("guarantors", 1)
                .containsEntry("paymentAddresses", 1).containsEntry("blacklistEntries", 1).containsEntry("fraudHolds", 3)
                .containsEntry("riskReviews", 3).containsEntry("accountComments", 6).containsEntry("auditEntries", 0);

        assertThat(this.db.queryForMap("SELECT * FROM m_payment_detail WHERE id = 1")).containsEntry("account_number", "[Erased]")
                .containsEntry("check_number", "[Erased]").containsEntry("bank_number", null).containsEntry("receipt_number", "R1");
        assertEquals("other", this.db.queryForObject("SELECT account_number FROM m_payment_detail WHERE id = 6", String.class));
        assertEquals("S-OTHER", this.db.queryForObject("SELECT external_id FROM m_savings_account WHERE id = 2", String.class));
        assertThat(this.db.queryForMap("SELECT * FROM m_guarantor WHERE id = 1")).containsEntry("firstname", "Erased")
                .containsEntry("lastname", null).containsEntry("dob", null).containsEntry("national_id_number", null);
        assertEquals("Neighbour", this.db.queryForObject("SELECT firstname FROM m_guarantor WHERE id = 2", String.class));
        assertThat(this.db.queryForMap("SELECT * FROM m_client_blacklist")).containsEntry("customer_name", "Erased client 20")
                .containsEntry("comments", null).containsEntry("reference", null).containsEntry("status", "REMOVED");
        assertThat(this.db.queryForList("SELECT reason FROM m_fraud_hold ORDER BY id", String.class)).containsExactly("[Erased]",
                "[Erased]", "[Erased]", "other");
        assertEquals(1, this.db.queryForObject("SELECT COUNT(*) FROM m_document WHERE parent_entity_type = 'loans'", Integer.class));

        assertThat(linked().erase(JANE)).as("safe to run again").containsEntry("paymentDetails", 5).containsEntry("accountExternalIds", 0);
        for (String table : List.of("m_client_blacklist", "m_fraud_hold", "m_client_risk_override", "m_client_risk_score",
                "m_client_industry_approval")) {
            this.db.execute("DROP TABLE " + table);
        }
        assertThat(linked().erase(JANE)).as("an installation without the tables").containsEntry("riskReviews", 0);
    }

    @Test
    void theAuditTrailKeepsWhoAndWhatButNotThePerson() {
        this.db.update("INSERT INTO m_savings_account (id, account_no, client_id) VALUES (1, 'S1', 20), (2, 'S2', 21)");
        this.db.update("INSERT INTO m_share_account (id, account_no, client_id) VALUES (1, 'H1', 20)");
        audit(1, "CLIENT", null, null, "{\"officeId\":1,\"firstname\":\"Jane\",\"lastname\":\"\",\"mobileNo\":null,\"active\":false,"
                + "\"contacts\":[{\"contactTypeId\":3,\"contactValue\":\"0711\",\"primary\":true}],\"amount\":10.50,\"phone\":\"0722\"}",
                "{\"clientId\":20,\"resourceId\":20,\"resourceExternalId\":\"X-1\"}");
        audit(2, "CLIENT", 21L, null, "{\"firstname\":\"Other\"}", "{\"clientId\":21}");
        audit(3, "CLIENT", null, null, "{\"firstname\":\"Near\"}", "{\"clientId\":120}");
        audit(4, "SAVINGSACCOUNT", null, 1L, "{\"transactionAmount\":5,\"note\":\"for Jane\",\"receiptNumber\":\"R1\"}", null);
        audit(5, "SAVINGSACCOUNT", null, 2L, "{\"note\":\"other\"}", null);
        audit(6, "FIAREPORT", 20L, null, "{\"grounds\":\"Jane\",\"notes\":\"Jane\"}", null);
        audit(7, "LEGALHOLD", 20L, null, "{\"reason\":\"Case 12\"}", null);
        audit(8, "CLIENT", 20L, null, "{\"firstname\":", null);
        audit(9, "CLIENT", 20L, null, "", null);
        audit(10, "SHAREACCOUNT", null, null, "{\"clientId\":\"20\",\"externalId\":\"H-1\"}", null);
        this.db.update("UPDATE m_portfolio_command_source SET maker_id = 7, result_resource_external_id = 'X-1' WHERE id IN (1, 2, 9)");
        this.db.update("INSERT INTO m_loan (id, account_no, client_id, loan_status_id) VALUES (4, 'L4', 20, 600), (5, 'L5', 21, 600)");
        this.db.update("INSERT INTO m_loan_transaction (id, loan_id) VALUES (40, 4), (50, 5)");
        command(1, "{\"firstName\":\"John\",\"age\":4,\"@class\":\"Family\"}", "{\"clientId\":20,\"changes\":{\"firstName\":\"John\"}}");
        command(2, "{\"resourceId\":20,\"type\":\"CLIENT\",\"note\":\"Jane\"}", "{\"entityId\":3}");
        command(3, "{\"resourceId\":20,\"type\":\"GROUP\",\"note\":\"group\"}", "{\"entityId\":4}");
        command(4, "{\"resourceId\":40,\"type\":\"LOAN_TRANSACTION\",\"note\":\"Jane\"}", null);
        command(5, "{\"resourceId\":50,\"type\":\"LOAN_TRANSACTION\",\"note\":\"other\"}", null);
        command(6, "{\"firstName\":\"Near\"}", "{\"clientId\":200}");
        command(7, "{\"note\":\"no type\"}", "not json");

        assertThat(linked().erase(JANE)).containsEntry("auditEntries", 8);
        assertThat(sent(1)).isEqualTo("{\"officeId\":1,\"firstname\":\"[Erased]\",\"lastname\":\"\",\"mobileNo\":null,\"active\":false,"
                + "\"contacts\":[{\"contactTypeId\":3,\"contactValue\":\"[Erased]\",\"primary\":true}],\"amount\":10.50,"
                + "\"phone\":\"[Erased]\"}");
        assertThat(this.db.queryForMap("SELECT * FROM m_portfolio_command_source WHERE id = 1")).containsEntry("maker_id", 7L)
                .containsEntry("result_resource_external_id", null)
                .containsEntry("result", "{\"clientId\":20,\"resourceId\":20,\"resourceExternalId\":\"[Erased]\"}");
        assertThat(sent(2)).contains("Other");
        assertThat(sent(3)).contains("Near");
        assertThat(sent(4)).isEqualTo("{\"transactionAmount\":5,\"note\":\"[Erased]\",\"receiptNumber\":\"R1\"}");
        assertThat(sent(5)).contains("other");
        assertThat(sent(6)).as("FIA reports are kept").contains("Jane");
        assertThat(sent(7)).contains("Case 12");
        assertThat(sent(8)).as("unreadable, so nothing of it is kept").isEqualTo("{}");
        assertThat(sent(9)).isEmpty();
        assertThat(sent(10)).isEqualTo("{\"clientId\":\"20\",\"externalId\":\"[Erased]\"}");
        assertThat(this.db.queryForList("SELECT request FROM m_command ORDER BY id", String.class)).containsExactly(
                "{\"firstName\":\"[Erased]\",\"age\":4,\"@class\":\"Family\"}",
                "{\"resourceId\":20,\"type\":\"CLIENT\",\"note\":\"[Erased]\"}",
                "{\"resourceId\":20,\"type\":\"GROUP\",\"note\":\"group\"}",
                "{\"resourceId\":40,\"type\":\"LOAN_TRANSACTION\",\"note\":\"[Erased]\"}",
                "{\"resourceId\":50,\"type\":\"LOAN_TRANSACTION\",\"note\":\"other\"}", "{\"firstName\":\"Near\"}",
                "{\"note\":\"no type\"}");
        assertThat(this.db.queryForObject("SELECT response FROM m_command WHERE id = 1", String.class)).doesNotContain("John");
        assertThat(linked().erase(JANE)).as("nothing left the second time").containsEntry("auditEntries", 0);
    }

    @Test
    void customersErasedEarlierGetTheNewStepOnce() {
        this.db.update("INSERT INTO m_privacy_erasure (client_id, status, queued_on_utc, erased_summary) VALUES"
                + " (20, 'ERASED', '2026-01-01 00:00:00', '{\"documents\":3}'), (21, 'ERASED', '2026-01-01 00:00:00', NULL),"
                + " (22, 'REJECTED', '2026-01-01 00:00:00', NULL)");
        this.db.update("INSERT INTO m_privacy_legal_hold (client_id, reason, placed_by, placed_on_utc) VALUES (21, 'Court case', 7,"
                + " '2026-01-01 00:00:00')");
        for (long client = 20; client <= 22; client++) {
            audit(client, "CLIENT", client, null, "{\"firstname\":\"Jane\"}", null);
        }
        service().runRetention();
        assertThat(sent(20)).contains("[Erased]");
        assertThat(sent(21)).as("a legal hold").contains("Jane");
        assertThat(sent(22)).as("not erased").contains("Jane");
        assertThat(this.db.queryForObject("SELECT erased_summary FROM m_privacy_erasure WHERE client_id = 20", String.class))
                .contains("\"documents\":3", "\"auditEntries\":1");

        this.db.update("UPDATE m_privacy_legal_hold SET released_on_utc = '2026-02-01 00:00:00'");
        audit(23, "CLIENT", JANE, null, "{\"firstname\":\"Later\"}", null);
        service().runRetention();
        assertThat(sent(21)).contains("[Erased]");
        assertThat(sent(23)).as("once only").contains("Later");
    }

    // ---- reading

    @Test
    void theQueueAndACustomersStatus() {
        service().runRetention();
        this.db.update("INSERT INTO m_privacy_erasure (client_id, status, queued_on_utc) VALUES (21, 'REJECTED', '2026-01-01 00:00:00')");
        this.db.update("INSERT INTO m_privacy_legal_hold (client_id, reason, placed_by, placed_on_utc) VALUES (20, 'Court case', 7,"
                + " '2026-01-01 00:00:00')");
        assertThat(queue(null, null)).hasSize(2);
        assertThat(queue("rejected, nonsense", null)).hasSize(1).first().satisfies(row -> assertThat(row).doesNotContainKey("blocks"));
        assertThat(queue("nonsense", null)).hasSize(2);
        assertThat(queue("QUEUED", 21L)).isEmpty();
        assertThat(queue("QUEUED", JANE).get(0)).containsKey("blocks").extractingByKey("legalHold").asString().contains("Court case");
        when(this.office.getHierarchy()).thenReturn(".2.");
        assertThat(queue(null, null)).as("own branch only").hasSize(1);
        when(this.user.getOffice()).thenReturn(null);
        assertThat(queue(null, null)).hasSize(2);

        assertThat(service().clientStatus(JANE)).containsEntry("closed", true).containsEntry("retentionEndsOn", "2026-12-15")
                .containsEntry("closedOnDate", "2016-12-15").containsEntry("fraudEngineChecked", false);
        assertThat(service().clientStatus(21L)).containsEntry("closed", false).containsEntry("retentionEndsOn", null)
                .containsEntry("legalHold", null);
        final Long id = this.db.queryForObject("SELECT id FROM m_privacy_erasure WHERE client_id = 21", Long.class);
        assertEquals(21L, service().clientOf(id));
        assertThrows(ErasureNotFoundException.class, () -> service().clientOf(99L));
        assertThrows(ErasureNotFoundException.class, () -> service().erasure(99L));
        assertThrows(ErasureNotFoundException.class, () -> service().approve(99L, command(null)));
    }

    // ---- set-up

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> queue(final String status, final Long client) {
        return (List<Map<String, Object>>) service().queue(status, client, 0, 50).get("items");
    }

    private void personalData() {
        this.db.update("UPDATE m_client SET mobile_no = '0700', email_address = 'jane@example.org', date_of_birth = '1980-01-01',"
                + " tax_identification_number = 'T1', image_id = 9 WHERE id = 20");
        this.db.update("INSERT INTO m_image VALUES (9, 'docs/photo.jpg', 1)");
        this.db.update("INSERT INTO m_client_identifier VALUES (4, 20, 'CM123')");
        this.db.update("INSERT INTO m_document (id, parent_entity_type, parent_entity_id, location, storage_type_enum) VALUES"
                + " (1, 'clients', 20, 'docs/a.pdf', 1), (2, 'client_identifiers', 4, 'other-store/b.pdf', 2), (3, 'clients', 20,"
                + " 'docs/locked.pdf', NULL)");
        this.db.update("INSERT INTO m_address VALUES (1, 'Own street'), (2, 'Shared street')");
        this.db.update("INSERT INTO m_client_address (client_id, address_id) VALUES (20, 1), (20, 2)");
        this.db.update("INSERT INTO m_client_contact (client_id, contact_value) VALUES (20, '0711')");
        this.db.update("INSERT INTO m_family_members (client_id, firstname) VALUES (20, 'John')");
        this.db.update("INSERT INTO m_client_other_bank_account (client_id, bank_name) VALUES (20, 'Bank')");
        this.db.update("INSERT INTO m_client_ubo (client_id, ubo_name) VALUES (20, 'Jane Doe')");
        this.db.update("INSERT INTO m_client_consent (client_id, evidence_document_id, notes) VALUES (20, 1, 'signed at home')");
        this.db.update("INSERT INTO m_loan (id, account_no, client_id, loan_status_id) VALUES (1, 'L1', 20, 600)");
        this.db.update("INSERT INTO m_note (client_id, loan_id, note) VALUES (20, NULL, 'a'), (NULL, 1, 'b'), (21, NULL, 'keep')");
        this.db.update("INSERT INTO sms_messages_outbound (client_id, mobile_no, message) VALUES (20, '0700', 'Dear Jane')");
        this.db.update("INSERT INTO scheduled_email_messages_outbound (client_id, email_address, email_subject, message) VALUES (20,"
                + " 'jane@example.org', 'Jane, your loan', 'Dear Jane')");
        this.db.update("INSERT INTO dt_extra VALUES (20, '0722', 'red')");
        // the shared address belongs to another customer too
        this.db.update("INSERT INTO m_client_address (client_id, address_id) VALUES (21, 2)");
        this.db.update("DELETE FROM m_client_address WHERE client_id = 21 AND address_id <> 2");
    }

    private void audit(final long id, final String entity, final Long client, final Long savings, final String sent, final String result) {
        this.db.update("INSERT INTO m_portfolio_command_source (id, entity_name, client_id, savings_account_id, command_as_json, result)"
                + " VALUES (?, ?, ?, ?, ?, ?)", id, entity, client, savings, sent, result);
    }

    private void command(final long id, final String request, final String response) {
        this.db.update("INSERT INTO m_command (id, request, response) VALUES (?, ?, ?)", id, request, response);
    }

    private String sent(final long id) {
        return this.db.queryForObject("SELECT command_as_json FROM m_portfolio_command_source WHERE id = ?", String.class, id);
    }

    private void linkedData() {
        this.db.update("INSERT INTO m_savings_account (id, account_no, client_id, external_id, reason_for_block) VALUES"
                + " (1, 'S1', 20, 'S-JANE', 'Jane asked'), (2, 'S2', 21, 'S-OTHER', NULL)");
        this.db.update("INSERT INTO m_loan (id, account_no, client_id, loan_status_id, external_id, npa_reason_note) VALUES"
                + " (1, 'L1', 20, 600, 'L-JANE', 'Jane lost her job'), (2, 'L2', 21, 600, NULL, NULL)");
        this.db.update("INSERT INTO m_share_account (id, account_no, client_id, external_id) VALUES (1, 'H1', 20, 'H-JANE')");
        this.db.update("INSERT INTO m_wc_loan (id, client_id, external_id) VALUES (1, 20, 'W-JANE')");
        this.db.update("INSERT INTO m_payment_detail (id, account_number, check_number, receipt_number) VALUES (1, 'acc', 'chk', 'R1'),"
                + " (2, 'acc', NULL, NULL), (3, 'acc', NULL, NULL), (4, 'acc', NULL, NULL), (5, 'acc', NULL, NULL), (6, 'other', NULL, NULL)");
        this.db.update("INSERT INTO m_savings_account_transaction (savings_account_id, payment_detail_id, reason_for_block) VALUES"
                + " (1, 1, 'Jane'), (2, 6, NULL), (1, NULL, NULL)");
        this.db.update("INSERT INTO m_loan_transaction (loan_id, payment_detail_id) VALUES (1, 2)");
        this.db.update("INSERT INTO m_client_transaction (client_id, payment_detail_id) VALUES (20, 3)");
        this.db.update("INSERT INTO m_share_account_transactions (account_id, payment_detail_id) VALUES (1, 4)");
        this.db.update("INSERT INTO m_wc_loan_transaction (wc_loan_id, payment_detail_id) VALUES (1, 5)");
        this.db.update("INSERT INTO m_guarantor (id, loan_id, type_enum, firstname, lastname, dob, national_id_number) VALUES"
                + " (1, 1, 3, 'Uncle', 'Doe', '1960-01-01', 'CM9'), (2, 2, 3, 'Neighbour', NULL, NULL, NULL), (3, 1, 1, NULL, NULL, NULL, NULL)");
        this.db.update("INSERT INTO interop_identifier (account_id, a_value) VALUES (1, '0700'), (2, '0799')");
        this.db.update("INSERT INTO m_client_blacklist (client_id, customer_name, status, reference, comments) VALUES"
                + " (20, 'Jane Doe', 'REMOVED', 'Case Jane', 'Jane')");
        this.db.update("INSERT INTO m_fraud_hold (entity_type, entity_id, status, reason, release_note) VALUES"
                + " ('CLIENT', 20, 'RELEASED', 'Jane', 'Jane'), ('SAVINGS_ACCOUNT', 1, 'RELEASED', 'Jane', NULL),"
                + " ('LOAN', 1, 'RELEASED', 'Jane', NULL), ('SAVINGS_ACCOUNT', 20, 'RELEASED', 'other', NULL)");
        this.db.update("INSERT INTO m_client_risk_override (client_id, reason, decision_note) VALUES (20, 'Jane', 'Jane')");
        this.db.update("INSERT INTO m_client_risk_score VALUES (20, 'Jane')");
        this.db.update("INSERT INTO m_client_industry_approval (client_id, reason) VALUES (20, 'Jane')");
        this.db.update("INSERT INTO m_loan_collateral (loan_id, description) VALUES (1, 'house of Jane')");
        this.db.update("INSERT INTO m_loan_reschedule_request (loan_id, reschedule_reason_comment) VALUES (1, 'Jane')");
        this.db.update("INSERT INTO m_wc_loan_note (wc_loan_id, note) VALUES (1, 'Jane')");
        this.db.update(
                "INSERT INTO m_document (id, parent_entity_type, parent_entity_id, location) VALUES (9, 'loans', 1, 'docs/loan.pdf')");
    }

    private int count(final String table) {
        final String where = "m_client_address".equals(table) ? " WHERE client_id = 20" : "";
        return this.db.queryForObject("SELECT COUNT(*) FROM " + table + where, Integer.class);
    }

    private List<String> blocks(final long client) {
        return blocks().blocks(blocks().client(client), true).stream().map(ErasureBlock::code).toList();
    }

    private ErasureBlock only() {
        final List<ErasureBlock> found = blocks().blocks(blocks().client(JANE), true);
        assertThat(found).hasSize(1);
        return found.get(0);
    }

    private ErasureBlockService blocks() {
        return new ErasureBlockService(this.db, settings(url()), client(url()));
    }

    private ClientAnonymiser anonymiser() {
        return new ClientAnonymiser(this.db, settings(url()), this.files, linked());
    }

    private LinkedDataEraser linked() {
        return new LinkedDataEraser(this.db, new AuditTrailMasker(this.db, settings(url())));
    }

    private ClientErasureService service() {
        return new ClientErasureService(this.db, this.context, mock(PrivacyAccessService.class), this.accessLog, blocks(), anonymiser(),
                linked(), client(url()), new FromJsonHelper());
    }

    @SuppressWarnings("unchecked")
    private static FraudEngineClient client(final String url) {
        return new FraudEngineClient(settings(url), mock(ObjectProvider.class));
    }

    private static PrivacySettings settings(final String url) {
        return new PrivacySettings(true, 15, 15, " DT_EXTRA.Phone,dt_extra.bad-name,", ".*phone.*", url, "key", 10);
    }

    private String url() {
        return this.engine == null ? ""
                : "http://" + this.engine.getAddress().getHostString() + ":" + this.engine.getAddress().getPort() + "/";
    }

    private void startEngine() throws Exception {
        this.engine = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.engine.createContext("/", exchange -> {
            this.asked.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                    + exchange.getRequestHeaders().getFirst("X-API-Key"));
            final byte[] body = this.engineAnswer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(this.engineStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        this.engine.start();
    }

    private static JsonCommand command(final String json) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.json()).thenReturn(json);
        when(command.commandId()).thenReturn(1L);
        return command;
    }

    private static JdbcTemplate database() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE", "sa",
                "");
        new ResourceDatabasePopulator(new ClassPathResource("erasure-schema.sql")).execute(source);
        return new JdbcTemplate(source);
    }
}
