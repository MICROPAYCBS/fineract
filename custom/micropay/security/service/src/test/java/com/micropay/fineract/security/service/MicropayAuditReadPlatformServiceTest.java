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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.data.AuditSearchData;
import org.apache.fineract.commands.data.request.AuditRequest;
import org.apache.fineract.infrastructure.audit.service.OrganizationWideAuditAccessReadService;
import org.apache.fineract.infrastructure.core.data.PaginationParameters;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.infrastructure.security.utils.SQLBuilder;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositProductData;
import org.apache.fineract.portfolio.savings.data.SavingsProductData;
import org.apache.fineract.portfolio.savings.service.DepositProductReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformService;
import org.apache.fineract.useradministration.data.AppUserData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.service.AppUserReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class MicropayAuditReadPlatformServiceTest {

    private static final long USER_ID = 7L;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Spy
    private FromJsonHelper json = new FromJsonHelper();
    @Mock
    private AppUserReadPlatformService users;
    @Mock
    private OfficeReadPlatformService offices;
    @Mock
    private ClientReadPlatformService clients;
    @Mock
    private LoanProductReadPlatformService loanProducts;
    @Mock
    private StaffReadService staff;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private PaginationParametersDataValidator paginationValidator;
    @Mock
    private SavingsProductReadPlatformService savingsProducts;
    @Mock
    private DepositProductReadPlatformService depositProducts;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private SqlValidator sqlValidator;
    @Mock
    private OrganizationWideAuditAccessReadService organizationWideAccess;

    @InjectMocks
    private MicropayAuditReadPlatformServiceImpl service;

    @Mock
    private AppUser user;
    @Mock
    private Office office;

    @BeforeEach
    void setUp() {
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        lenient().when(this.user.getOffice()).thenReturn(this.office);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.office.getHierarchy()).thenReturn(".2.");
    }

    // whose entries are listed

    @Test
    void aBranchUserSeesOnlyTheEntriesOfTheirOffices() {
        this.service.retrieveAuditEntries(new SQLBuilder(), false);

        assertThat(listSql()).contains("o2.hierarchy like '.2.%'").contains("order by aud.id DESC limit").doesNotContain("command_as_json");
    }

    @Test
    void headOfficeSeesEveryEntry() {
        when(this.office.getHierarchy()).thenReturn(".");

        this.service.retrieveAuditEntries(new SQLBuilder(), true);

        assertThat(listSql()).doesNotContain("o2.hierarchy").contains("aud.command_as_json");
    }

    @Test
    void aBranchUserWithTheOrganizationWideViewSeesEveryAuditEntry() {
        lenient().when(this.organizationWideAccess.isOrganizationWideAuditViewEnabledForCurrentUser()).thenReturn(true);

        this.service.retrieveAuditEntries(new SQLBuilder(), false);

        assertThat(listSql()).doesNotContain("o2.hierarchy");
    }

    /** The organization-wide view is for reading the audit log, not for approving other branches' commands. */
    @Test
    void theApprovalListStaysWithinTheBranchEvenWithTheOrganizationWideView() {
        lenient().when(this.organizationWideAccess.isOrganizationWideAuditViewEnabledForCurrentUser()).thenReturn(true);
        final SQLBuilder criteria = new SQLBuilder();

        this.service.retrieveAllEntriesToBeChecked(criteria, false);

        assertThat(listSql()).contains("o2.hierarchy like '.2.%'").contains("aud.status = ");
        assertThat(criteria.getArguments()).containsExactly(2);
    }

    @Test
    void aCheckerSeesOnlyWhatTheirRolesMayApprove() {
        when(this.user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")).thenReturn(true);

        this.service.retrieveAllEntriesToBeChecked(new SQLBuilder(), false);

        assertThat(listSql()).contains("m_role_permission").contains("ur.appuser_id = " + USER_ID);
    }

    @Test
    void aCheckerSuperUserIsNotLimitedByRole() {
        this.service.retrieveAllEntriesToBeChecked(new SQLBuilder(), false);

        assertThat(listSql()).doesNotContain("m_role_permission");
    }

    @Test
    void aPageIsSortedLimitedAndCheckedForInjection() {
        when(this.sqlGenerator.calcFoundRows()).thenReturn("");
        when(this.sqlGenerator.limit(20, 40)).thenReturn("LIMIT 20 OFFSET 40");
        final PaginationParameters page = PaginationParameters.builder().paged(true).orderBy("madeOnDate").sortOrder("DESC").limit(20)
                .offset(40).build();

        this.service.retrievePaginatedAuditEntries(new SQLBuilder(), false, page);

        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(this.paginationHelper).fetchPage(eq(this.jdbcTemplate), sql.capture(), any(Object[].class), any(RowMapper.class));
        assertThat(sql.getValue()).contains("o2.hierarchy like '.2.%'").contains("madeOnDate DESC").endsWith("LIMIT 20 OFFSET 40");
        verify(this.sqlValidator).validate("madeOnDate");
        verify(this.sqlValidator).validate("DESC");
        verify(this.paginationValidator).validateParameterValues(eq(page), any(), eq("audits"));
        verify(this.columnValidator).validateSqlInjection(any(), eq("LIMIT 20 OFFSET 40"));
    }

    // filters

    @Test
    void filtersAreSentAsArgumentsAndNeverAsSql() {
        final AuditRequest request = new AuditRequest();
        request.setActionName("CREATE");
        request.setEntityName("LOAN' or 1=1 --");
        request.setMakerId(3L);
        request.setCheckerId(4L);
        request.setProcessingResult("awaiting approval");
        request.setClientId(9L);

        final SQLBuilder criteria = this.service.getExtraCriteria(request);

        assertThat(criteria.getSQLTemplate()).doesNotContain("1=1").contains("aud.entity_name like");
        assertThat(criteria.getArguments()).contains("CREATE", "LOAN' or 1=1 --%", 3L, 4L, 2, 9L);
    }

    @Test
    void eachDateLimitCoversBothDateColumns() {
        final AuditRequest request = new AuditRequest();
        request.setMakerDateTimeFrom("2026-01-01 00:00:00");
        request.setMakerDateTimeTo("2026-01-02 00:00:00");
        request.setCheckerDateTimeFrom("2026-01-03 00:00:00");
        request.setCheckerDateTimeTo("2026-01-04 00:00:00");

        final SQLBuilder criteria = this.service.getExtraCriteria(request);

        assertThat(criteria.getSQLTemplate()).contains("aud.made_on_date >=", "aud.made_on_date_utc >=", "aud.made_on_date <=",
                "aud.made_on_date_utc <=", "aud.checked_on_date >=", "aud.checked_on_date_utc >=", "aud.checked_on_date <=",
                "aud.checked_on_date_utc <=");
        assertThat(criteria.getArguments()).hasSize(8);
    }

    @Test
    void noFilterAddsNoCondition() {
        assertThat(this.service.getExtraCriteria(new AuditRequest()).getArguments()).isEmpty();
    }

    // names in place of ids

    @Test
    void idsAreShownAsNames() {
        final OfficeData branch = mock(OfficeData.class);
        when(branch.getName()).thenReturn("Jinja");
        when(this.offices.retrieveOffice(2L)).thenReturn(branch);
        final ClientData client = mock(ClientData.class);
        when(client.getDisplayName()).thenReturn("Jane Doe");
        when(this.clients.retrieveOne(9L)).thenReturn(client);

        assertThat(shown("CLIENT", "{\"officeId\":2,\"clientId\":\"9\",\"note\":\"kept\"}")).contains("\"officeName\":\"Jinja\"")
                .contains("\"clientName\":\"Jane Doe\"").contains("\"note\":\"kept\"").doesNotContain("officeId")
                .doesNotContain("clientId");
    }

    @ParameterizedTest
    @CsvSource({ "loanOfficerId,loanOfficerName", "fieldOfficerId,fieldOfficerName", "staffId,staffName" })
    void staffIdsAreShownAsNames(final String id, final String name) {
        when(this.staff.retrieveStaff(5L)).thenReturn(StaffData.builder().id(5L).displayName("Okello, Paul").build());

        assertThat(shown("LOAN", "{\"" + id + "\":5}")).isEqualTo("{\"" + name + "\":\"Okello, Paul\"}");
    }

    @Test
    void theProductNameComesFromTheKindOfAccount() {
        final LoanProductData loan = mock(LoanProductData.class);
        when(loan.getName()).thenReturn("Business loan");
        when(this.loanProducts.retrieveLoanProduct(1L)).thenReturn(loan);
        final SavingsProductData savings = mock(SavingsProductData.class);
        when(savings.getName()).thenReturn("Ordinary savings");
        when(this.savingsProducts.retrieveOne(1L)).thenReturn(savings);
        final DepositProductData recurring = mock(DepositProductData.class);
        when(recurring.getName()).thenReturn("Monthly deposit");
        when(this.depositProducts.retrieveOne(DepositAccountType.RECURRING_DEPOSIT, 1L)).thenReturn(recurring);
        final DepositProductData fixed = mock(DepositProductData.class);
        when(fixed.getName()).thenReturn("Fixed deposit");
        when(this.depositProducts.retrieveOne(DepositAccountType.FIXED_DEPOSIT, 1L)).thenReturn(fixed);

        assertThat(List.of("LOAN", "SAVINGSACCOUNT", "RECURRINGDEPOSITACCOUNT", "FIXEDDEPOSITACCOUNT", "OTHER"))
                .extracting(entity -> shown(entity, "{\"productId\":1}")).containsExactly("{\"productName\":\"Business loan\"}",
                        "{\"productName\":\"Ordinary savings\"}", "{\"productName\":\"Monthly deposit\"}",
                        "{\"productName\":\"Fixed deposit\"}", "{\"productName\":\"\"}");
    }

    @ParameterizedTest
    @CsvSource({ "LOAN,interestType,0", "SAVINGSPRODUCT,interestCalculationType,1" })
    void typeCodesAreShownAsText(final String entity, final String type, final int code) {
        assertThat(shown(entity, "{\"" + type + "\":" + code + "}")).startsWith("{\"" + type + "\":\"").doesNotContain(":" + code);
    }

    /** These entries used to answer 501, for example a savings account opened for a group. */
    @ParameterizedTest
    @CsvSource({ "officeId,officeName", "clientId,clientName", "productId,productName", "staffId,staffName",
            "loanOfficerId,loanOfficerName", "fieldOfficerId,fieldOfficerName" })
    void anIdSentAsNullIsShownAsABlankName(final String id, final String name) {
        assertThat(shown("SAVINGSACCOUNT", "{\"" + id + "\":null}")).isEqualTo("{\"" + name + "\":\"\"}");
        verifyNoInteractions(this.offices, this.clients, this.staff, this.savingsProducts);
    }

    @Test
    void aTypeSentAsNullDoesNotBreakTheEntry() {
        assertThat(shown("LOAN", "{\"interestType\":null,\"note\":\"kept\"}")).contains("\"note\":\"kept\"");
        assertThat(shown("SAVINGSPRODUCT", "{\"interestCalculationType\":null,\"note\":\"kept\"}")).contains("\"note\":\"kept\"");
    }

    /** These entries used to answer 500 or 400, for example a deleted datatable. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "\"\"", "[1]" })
    void anEntryWithoutAJsonObjectIsShownAsItIs(final String command) {
        assertThat(shown("DATATABLE", command)).isEqualTo(command);
    }

    // search form

    @Test
    void theAuditSearchFormListsAllUsersOnlyWithTheOrganizationWideView() {
        when(this.sqlGenerator.escape("grouping")).thenReturn("grouping");
        final AppUserData own = AppUserData.dropdown(1L, "own");
        final AppUserData all = AppUserData.dropdown(2L, "all");
        when(this.users.retrieveSearchTemplate()).thenReturn(List.of(own));
        when(this.users.retrieveAllSearchTemplate()).thenReturn(List.of(all));

        when(this.organizationWideAccess.isOrganizationWideAuditViewEnabledForCurrentUser()).thenReturn(false, true);
        final AuditSearchData limited = this.service.retrieveSearchTemplate("audit");
        final AuditSearchData wide = this.service.retrieveSearchTemplate("audit");
        final AuditSearchData approvals = this.service.retrieveSearchTemplate("makerchecker");

        assertThat(limited).extracting("appUsers").isEqualTo(List.of(own));
        assertThat(wide).extracting("appUsers").isEqualTo(List.of(all));
        assertThat(approvals).extracting("appUsers").isEqualTo(List.of(own));
        assertThat(approvals).extracting("statuses").isNull();
    }

    @Test
    void anUnknownSearchFormIsRefused() {
        assertThatThrownBy(() -> this.service.retrieveSearchTemplate("other")).isInstanceOf(PlatformDataIntegrityException.class);
    }

    private String shown(final String entityName, final String command) {
        return this.service.replaceIdsOnAuditData(AuditData.builder().entityName(entityName).commandAsJson(command).build())
                .getCommandAsJson();
    }

    @SuppressWarnings("unchecked")
    private String listSql() {
        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(this.jdbcTemplate).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        return sql.getValue();
    }
}
