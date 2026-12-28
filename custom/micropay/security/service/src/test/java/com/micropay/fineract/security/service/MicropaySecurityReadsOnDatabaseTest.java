/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.exception.CommandNotFoundException;
import org.apache.fineract.infrastructure.audit.service.OrganizationWideAuditAccessReadService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.SQLBuilder;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.useradministration.data.AppUserData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.service.RoleReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** The audit log and the user list read from a real (in-memory) database, for users of different branches. */
class MicropaySecurityReadsOnDatabaseTest {

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final OrganizationWideAuditAccessReadService organizationWide = mock(OrganizationWideAuditAccessReadService.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final AppUser caller = mock(AppUser.class);
    private JdbcTemplate jdbc;
    private MicropayAuditReadPlatformServiceImpl audits;
    private MicropayAppUserReadPlatformServiceImpl users;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("security-schema.sql")).execute(source);
        this.jdbc = new JdbcTemplate(source);
        final SQLQueryFactory queries = new SQLQueryFactory(new Configuration(PostgreSQLTemplates.builder().build()), source);
        this.audits = new MicropayAuditReadPlatformServiceImpl(this.jdbc, this.context, new FromJsonHelper(), null, null, null, null, null,
                null, null, null, null, null, null, null, queries, this.organizationWide);
        this.users = new MicropayAppUserReadPlatformServiceImpl(this.context, this.jdbc, mock(OfficeReadPlatformService.class),
                mock(RoleReadPlatformService.class), this.userRepository);
        when(this.context.authenticatedUser()).thenReturn(this.caller);
        when(this.organizationWide.isOrganizationWideAuditViewEnabledForCurrentUser()).thenReturn(false);
        callerOf(".");
        this.jdbc.update(
                "INSERT INTO m_staff VALUES (9, 2, 'Paul', 'Okello', 'Okello, Paul', TRUE, 'S-9', '0700000000', TRUE, '2024-02-01')");
        this.jdbc.update("INSERT INTO m_appuser (id, office_id, staff_id, username, firstname, lastname, email, totp_enabled, is_deleted)"
                + " VALUES (1, 1, NULL, 'admin', 'Ada', 'Min', 'ada@example.org', FALSE, FALSE),"
                + " (2, 2, 9, 'paul', 'Paul', 'Okello', 'paul@example.org', TRUE, FALSE),"
                + " (3, 3, NULL, 'jane', 'Jane', 'Doe', 'jane@example.org', FALSE, FALSE),"
                + " (4, 2, NULL, '4_DELETED_joe', 'Joe', 'Gone', 'joe@example.org', FALSE, TRUE)");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void callerOf(final String hierarchy) {
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(hierarchy);
        when(this.caller.getOffice()).thenReturn(office);
    }

    private void entry(final long id, final long office) {
        this.jdbc.update(
                "INSERT INTO m_portfolio_command_source (id, action_name, entity_name, office_id, maker_id, made_on_date, status,"
                        + " command_as_json) VALUES (?, 'UPDATE', 'CLIENT', ?, 1, '2026-01-05 09:00:00', 1, '{\"note\":\"kept\"}')",
                id, office);
    }

    /** An approved loan: it was submitted for the client only, and the loan and accounts came with the result. */
    private void fullEntry() {
        this.jdbc.update("INSERT INTO m_group_level VALUES (2, 'Group')");
        this.jdbc.update("INSERT INTO m_group VALUES (30, 2, 'Traders')");
        this.jdbc.update("INSERT INTO m_client VALUES (20, 'Jane Doe')");
        this.jdbc.update("INSERT INTO m_loan VALUES (40, '000040')");
        this.jdbc.update("INSERT INTO m_savings_account VALUES (50, '000050')");
        this.jdbc.update("INSERT INTO m_portfolio_command_source VALUES (100, 'CREATE', 'LOAN', 2, NULL, 20, NULL, NULL, '/loans/40', NULL,"
                + " NULL, '{\"note\":\"kept\"}', 2, '2026-01-05 09:00:00', 1, '2026-01-05 10:00:00', 1, 5, NULL,"
                + " '2026-01-05 06:00:00+00', '2026-01-05 07:00:00+00', NULL, NULL, NULL, '10.0.0.1', 2, 30, 20, 40, 50, 5, 'T-1', 40,"
                + " 'R-1', 41, 'SR-1', 'L-1', TRUE, TRUE)");
    }

    // ---- audit

    @Test
    void theListAndTheSingleEntryShowTheSame() {
        fullEntry();

        final AuditData single = this.audits.retrieveAuditEntry(100L);
        final AuditData listed = this.audits.retrieveAuditEntries(new SQLBuilder(), true).getFirst();

        assertThat(single).usingRecursiveComparison()
                .withEqualsForFields((a, b) -> instant(a).equals(instant(b)), "madeOnDate", "checkedOnDate").isEqualTo(listed);
        assertThat(single.getMaker()).isEqualTo("paul");
        assertThat(single.getChecker()).isEqualTo("admin");
        assertThat(single.getProcessingResult()).isEqualTo("Processed");
        assertThat(single.getOfficeName()).isEqualTo("Jinja");
        assertThat(single.getGroupName()).isEqualTo("Traders");
        assertThat(single.getGroupLevelName()).isEqualTo("Group");
        assertThat(single.getClientName()).isEqualTo("Jane Doe");
        assertThat(single.getLoanAccountNo()).isEqualTo("000040");
        assertThat(single.getSavingsAccountNo()).isEqualTo("000050");
        assertThat(single.getLoanId()).isEqualTo(40L);
        assertThat(single.getSubmittedLoanId()).as("the request did not know the loan yet").isNull();
        assertThat(single.getSubmittedClientId()).isEqualTo(20L);
        assertThat(single.getMadeOnDate().toInstant()).isEqualTo(Instant.parse("2026-01-05T06:00:00Z"));
    }

    private static Instant instant(final Object date) {
        return ((java.time.ZonedDateTime) date).toInstant();
    }

    /** Entries of before the UTC columns hold the time of the tenant's own zone, and never had a checker. */
    @Test
    void anOldEntryShowsTheTenantsTime() {
        entry(1, 2);

        final AuditData single = this.audits.retrieveAuditEntry(1L);
        final AuditData listed = this.audits.retrieveAuditEntries(new SQLBuilder(), false).getFirst();

        assertThat(single.getMadeOnDate().toInstant()).isEqualTo(Instant.parse("2026-01-05T06:00:00Z"));
        assertThat(listed.getMadeOnDate().toInstant()).isEqualTo(Instant.parse("2026-01-05T06:00:00Z"));
        assertThat(single.getCheckedOnDate()).isNull();
        assertThat(listed.getCheckedOnDate()).isNull();
        assertThat(single.getCommandAsJson()).isEqualTo("{\"note\":\"kept\"}");
        assertThat(listed.getCommandAsJson()).as("the list leaves the request out unless it is asked for").isNull();
    }

    @ParameterizedTest
    @CsvSource({ "., false, 4 3 2 1", ".2., false, 4 2", ".3., false, 3", ".3., true, 4 3 2 1" })
    void anEntryIsReadOnlyByItsOwnBranchHeadOfficeOrTheOrganizationWideView(final String hierarchy, final boolean wide, final String seen) {
        for (final long office : new long[] { 1, 2, 3, 4 }) {
            entry(office, office);
        }
        callerOf(hierarchy);
        when(this.organizationWide.isOrganizationWideAuditViewEnabledForCurrentUser()).thenReturn(wide);
        final List<String> ids = List.of(seen.split(" "));

        assertThat(this.audits.retrieveAuditEntries(new SQLBuilder(), false)).extracting(a -> String.valueOf(a.getId()))
                .containsExactlyElementsOf(ids);
        for (final long id : new long[] { 1, 2, 3, 4 }) {
            if (ids.contains(String.valueOf(id))) {
                assertThat(this.audits.retrieveAuditEntry(id).getId()).isEqualTo(id);
            } else {
                assertThatThrownBy(() -> this.audits.retrieveAuditEntry(id)).isInstanceOf(CommandNotFoundException.class);
            }
        }
    }

    @Test
    void anEntryThatDoesNotExistIsNotFound() {
        assertThatThrownBy(() -> this.audits.retrieveAuditEntry(99L)).isInstanceOf(CommandNotFoundException.class);
    }

    // ---- users

    @Test
    void theUserListShowsTheUsersOfTheCallersBranchesWithTheirStaff() {
        assertThat(this.users.retrieveAllUsers()).extracting(AppUserData::getUsername).containsExactly("admin", "jane", "paul");

        callerOf(".2.");
        assertThat(this.users.retrieveAllUsers()).singleElement().satisfies(user -> {
            assertThat(user).extracting("id", "firstname", "email", "officeName", "totpEnabled").containsExactly(2L, "Paul",
                    "paul@example.org", "Jinja", true);
            assertThat(user).extracting("staff").satisfies(MicropaySecurityReadsOnDatabaseTest::isPaul);
        });
    }

    private static void isPaul(final Object staff) {
        assertThat((StaffData) staff).extracting(StaffData::getId, StaffData::getDisplayName, StaffData::getOfficeName,
                StaffData::getMobileNo, StaffData::getJoiningDate)
                .containsExactly(9L, "Okello, Paul", "Jinja", "0700000000", LocalDate.of(2024, 2, 1));
    }

    @Test
    void theSearchListsHoldNamesOnlyAndNoDeletedUser() {
        callerOf(".3.");

        assertThat(this.users.retrieveSearchTemplate()).extracting(AppUserData::getUsername).containsExactly("jane");
        assertThat(this.users.retrieveAllSearchTemplate()).extracting(AppUserData::getUsername).containsExactly("admin", "jane", "paul");
    }

    @Test
    void oneUserIsShownWithTheStaffMember() {
        final AppUser paul = mock(AppUser.class);
        final Office jinja = mock(Office.class);
        final Staff staff = mock(Staff.class);
        when(jinja.getHierarchy()).thenReturn(".2.");
        when(paul.getOffice()).thenReturn(jinja);
        when(paul.getRoles()).thenReturn(Set.of());
        when(paul.getStaff()).thenReturn(staff);
        when(paul.getStaffId()).thenReturn(9L);
        when(this.userRepository.findById(any())).thenReturn(Optional.of(paul));

        assertThat(this.users.retrieveUser(2L)).extracting("staff").satisfies(MicropaySecurityReadsOnDatabaseTest::isPaul);

        when(paul.getStaffId()).thenReturn(10L);
        assertThat(this.users.retrieveUser(2L)).extracting("staff").as("a staff member removed meanwhile").isNull();
    }

    @Test
    void theNewUserFormOffersOfficesAndRoles() {
        assertThat(this.users.retrieveNewUserDetails()).extracting("allowedOffices", "availableRoles").containsExactly(new ArrayList<>(),
                new ArrayList<>());
    }
}
