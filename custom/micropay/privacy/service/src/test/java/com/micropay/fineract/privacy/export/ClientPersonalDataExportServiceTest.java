/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.micropay.fineract.privacy.consent.ClientConsentService;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The data subject access export: who may run it, that it is logged with a reason, how rows are labelled, and that
 * nothing about an investigation is read. The SQL itself runs only against a database, so it is not checked here.
 */
@ExtendWith(MockitoExtension.class)
class ClientPersonalDataExportServiceTest {

    private static final long CLIENT_ID = 21L;
    private static final long USER_ID = 7L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PrivacyAccessService accessService;
    @Mock
    private PrivacyAccessLogService accessLog;
    @Mock
    private ClientConsentService consentService;
    @Mock
    private AppUser user;

    private ClientPersonalDataExportService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 23))));
        this.service = new ClientPersonalDataExportService(this.context, this.jdbcTemplate, new FromJsonHelper(), this.accessService,
                this.accessLog, this.consentService);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.user.getUsername()).thenReturn("dpo");
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        lenient().when(this.consentService.consentData(CLIENT_ID))
                .thenAnswer(call -> new LinkedHashMap<>(Map.of("clientId", CLIENT_ID, "current", List.of(), "history", List.of())));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static Map<String, Object> row(final Object... keysAndValues) {
        final Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            row.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return row;
    }

    private void rows(final String sql, final List<Map<String, Object>> rows) {
        lenient().when(this.jdbcTemplate.queryForList(contains(sql), any(Object[].class))).thenReturn(rows);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(final Map<String, Object> from, final String key) {
        return (List<Map<String, Object>>) from.get(key);
    }

    // ---- the export command

    @Test
    void anExportIsLoggedWithItsReason() {
        final CommandProcessingResult result = this.service.recordExport(CLIENT_ID,
                JsonCommand.from("{\"reason\":\" Customer request 14 \"}"));

        verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        verify(this.accessLog).record(USER_ID, CLIENT_ID, PrivacyItem.EXPORT, "Personal data export. Reason: Customer request 14", false,
                null, null);
        assertThat(result.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(result.getChanges()).containsEntry("reason", "Customer request 14");
    }

    @Test
    void anExportNeedsAReason() {
        for (String json : new String[] { null, "{}", "{\"reason\":\" \"}", "{\"reason\":\"" + "x".repeat(501) + "\"}" }) {
            assertThrows(PlatformApiDataValidationException.class, () -> this.service.recordExport(CLIENT_ID, JsonCommand.from(json)));
        }
        assertThrows(UnsupportedParameterException.class,
                () -> this.service.recordExport(CLIENT_ID, JsonCommand.from("{\"reason\":\"Asked\",\"months\":60}")));
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void aClientOutsideTheUsersOfficeIsNotExported() {
        doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(this.user, CLIENT_ID);

        assertThrows(ClientNotFoundException.class,
                () -> this.service.recordExport(CLIENT_ID, JsonCommand.from("{\"reason\":\"Customer request\"}")));
        assertThrows(ClientNotFoundException.class, () -> this.service.requireCanExport(this.user, CLIENT_ID));

        verifyNoInteractions(this.accessLog);
    }

    @Test
    void exportingNeedsItsOwnPermission() {
        doThrow(new NoAuthorizationException("no")).when(this.user).validateHasPermissionTo("EXPORT_CLIENTPERSONALDATA");

        assertThrows(NoAuthorizationException.class, () -> this.service.requireCanExport(this.user, CLIENT_ID));
    }

    // ---- the data

    @Test
    void theExportSaysWhoMadeItAndWhichPeriodItCovers() {
        final Map<String, Object> export = this.service.export(CLIENT_ID, this.user);

        assertThat(export).containsOnlyKeys("export", "client", "identifiers", "addresses", "contacts", "familyMembers", "incomeSources",
                "complianceProfile", "otherBankAccounts", "beneficialOwners", "industryApprovals", "datatables", "consents",
                "savingsAccounts", "loans", "shareAccounts", "notes", "documents");
        assertThat(export.get("export")).asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
                .containsEntry("generatedBy", "dpo").containsEntry("transactionsFrom", "2025-12-23")
                .containsEntry("transactionsTo", "2026-12-23").containsEntry("transactionMonths", 12);
        assertThat(export.get("consents")).isEqualTo(Map.of("current", List.of(), "history", List.of()));
        assertThat(export.get("client")).isNull();
        assertThat(export.get("complianceProfile")).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void codesInTheProfileBecomeWords() {
        rows("FROM m_client c JOIN m_office", List.of(row("id", CLIENT_ID, "first_name", "Amina", "date_of_birth",
                Date.valueOf("1990-05-17"), "status_enum", 300, "legal_form_enum", 1, "gender_enum", null)));
        rows("FROM m_client_identifier ci LEFT JOIN", List.of(row("document_number", "CM900", "status", 200)));

        final Map<String, Object> export = this.service.export(CLIENT_ID, this.user);

        final Map<String, Object> client = (Map<String, Object>) export.get("client");
        assertThat(client).containsEntry("firstName", "Amina").containsEntry("dateOfBirth", "1990-05-17").containsEntry("status", "Active")
                .containsEntry("legalForm", "Person").containsEntry("gender", null).containsEntry("nonPerson", null)
                .doesNotContainKeys("statusEnum", "legalFormEnum", "genderEnum");
        assertThat(list(export, "identifiers")).containsExactly(row("documentNumber", "CM900", "status", "Active"));
    }

    @Test
    void savingsTransactionsLeaveOutHoldsAndAccruals() {
        rows("FROM m_savings_account sa", List.of(row("id", 5L, "account_no", "000005", "deposit_type_enum", 100, "status_enum", 300),
                row("id", 6L, "account_no", "000006", "deposit_type_enum", 200, "status_enum", 300)));
        lenient()
                .when(this.jdbcTemplate.queryForList(contains("FROM m_savings_account_transaction t"), eq((Object) 5L),
                        eq((Object) Date.valueOf("2025-12-23")), eq((Object) Date.valueOf("2026-12-23"))))
                .thenReturn(List.of(row("type_enum", 1, "amount", new BigDecimal("1500.500000")), row("type_enum", 10),
                        row("type_enum", 20), row("type_enum", 21)));

        final List<Map<String, Object>> accounts = list(this.service.export(CLIENT_ID, this.user), "savingsAccounts");

        assertThat(accounts).extracting(a -> a.get("accountType")).containsExactly("Savings", "Fixed deposit");
        assertThat(accounts.get(0)).containsEntry("status", "Active").doesNotContainKeys("id", "statusEnum", "depositTypeEnum");
        assertThat(list(accounts.get(0), "transactions")).containsExactly(row("amount", "1500.5", "type", "Deposit"));
        assertThat(list(accounts.get(1), "transactions")).isEmpty();
    }

    @Test
    void loanTransactionsLeaveOutAccruals() {
        rows("FROM m_loan l", List.of(row("id", 9L, "account_no", "000009", "loan_status_id", 300)));
        lenient()
                .when(this.jdbcTemplate.queryForList(contains("FROM m_loan_transaction t"), eq((Object) 9L),
                        eq((Object) Date.valueOf("2025-12-23")), eq((Object) Date.valueOf("2026-12-23"))))
                .thenReturn(List.of(row("type_enum", 2), row("type_enum", 10), row("type_enum", 32), row("type_enum", 34)));

        final List<Map<String, Object>> loans = list(this.service.export(CLIENT_ID, this.user), "loans");

        assertThat(loans).hasSize(1);
        assertThat(loans.get(0)).containsEntry("status", "Active").doesNotContainKeys("id", "loanStatusId");
        assertThat(list(loans.get(0), "transactions")).containsExactly(row("type", "Repayment"));
    }

    @Test
    void datatablesAreExportedWithoutTheClientIdAndOnlyWhenTheyHaveRows() {
        lenient().when(this.jdbcTemplate.queryForList(contains("FROM x_registered_table"), eq(String.class)))
                .thenReturn(List.of("dt_kin", "dt_empty", "dt_bad; DROP TABLE m_client"));
        lenient().when(this.jdbcTemplate.queryForList("SELECT * FROM dt_kin WHERE client_id = ?", CLIENT_ID))
                .thenReturn(List.of(row("CLIENT_ID", CLIENT_ID, "Next of kin", "Musa")));

        final Map<String, Object> export = this.service.export(CLIENT_ID, this.user);

        assertThat(list(export, "datatables")).containsExactly(row("name", "dt_kin", "rows", List.of(row("Next of kin", "Musa"))));
        verify(this.jdbcTemplate, never()).queryForList(contains("DROP TABLE"), any(Object[].class));
    }

    /** Telling a customer about an investigation is an offence: no query may touch these tables and columns. */
    @Test
    void nothingAboutAnInvestigationIsRead() {
        rows("FROM m_savings_account sa", List.of(row("id", 5L)));
        rows("FROM m_loan l", List.of(row("id", 9L)));

        this.service.export(CLIENT_ID, this.user);

        final List<String> queries = mockingDetails(this.jdbcTemplate).getInvocations().stream()
                .map(call -> ((String) call.getArgument(0)).toLowerCase(Locale.ROOT)).toList();
        assertThat(queries).hasSizeGreaterThan(15);
        assertThat(queries).allSatisfy(sql -> assertThat(sql).doesNotContain("m_fia", "fraud", "alert", "watchlist", "blacklist", "risk",
                "scoring", "on_hold", "reason_for_block", "sub_status", "m_privacy_access_log"));
    }
}
