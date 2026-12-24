/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.matches;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientNonPerson;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.mapper.ClientMapper;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagement;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagementRepositoryWrapper;
import org.apache.fineract.portfolio.collateralmanagement.domain.CollateralManagementDomain;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassReadPlatformService;
import org.apache.fineract.portfolio.group.data.GroupGeneralData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * The client list's filters and office limit, group members and lookups, and how a client row is read. The database is
 * mocked, so the queries themselves are not run here.
 */
@ExtendWith(MockitoExtension.class)
class MicropayClientReadPlatformServiceImplQueriesTest {

    private static final long CLIENT_ID = 21L;
    private static final long GROUP_ID = 31L;
    private static final String VISIBLE = " where (o.hierarchy like ? or transferToOffice.hierarchy like ?) ";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CodeValueReadPlatformService codeValues;
    @Mock
    private PaginationHelper pagination;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private ClientCollateralManagementRepositoryWrapper collaterals;
    @Mock
    private ClientRepositoryWrapper clients;
    @Mock
    private ClientNonPersonRepositoryWrapper nonPersons;
    @Mock
    private ClientMapper clientMapper;
    @Mock
    private InputValidator inputValidator;
    @Mock
    private CrossBranchClientAccessReadService crossBranch;
    @Mock
    private CustomerClassReadPlatformService customerClasses;

    @InjectMocks
    private MicropayClientReadPlatformServiceImpl service;

    private record Query(String sql, List<Object> args, RowMapper<ClientData> mapper) {

        String conditions() {
            return this.sql.substring(this.sql.indexOf(" where "));
        }
    }

    @BeforeEach
    void setUp() {
        lenient().when(this.context.officeHierarchy()).thenReturn(".2.");
        final Office office = mock(Office.class);
        lenient().when(office.getHierarchy()).thenReturn(".2.");
        final AppUser user = mock(AppUser.class);
        lenient().when(user.getOffice()).thenReturn(office);
        lenient().when(this.context.authenticatedUser()).thenReturn(user);
    }

    private static RowMapper<ClientData> anyMapper() {
        return ArgumentMatchers.any();
    }

    private Query search(final SearchParameters parameters) {
        this.service.retrieveAll(parameters);
        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        final ArgumentCaptor<RowMapper<ClientData>> mapper = ArgumentCaptor.captor();
        verify(this.pagination).fetchPage(any(JdbcTemplate.class), sql.capture(), args.capture(), mapper.capture());
        return new Query(sql.getValue(), List.of(args.getValue()), mapper.getValue());
    }

    private Query membersOfGroup() {
        this.service.retrieveClientMembersOfGroup(GROUP_ID);
        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        final ArgumentCaptor<RowMapper<ClientData>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(sql.capture(), mapper.capture(), args.capture());
        return new Query(sql.getValue(), List.of(args.getValue()), mapper.getValue());
    }

    // ---- the client list

    @Test
    void theListIsLimitedToTheUsersOffices() {
        final Query query = search(null);

        assertThat(query.conditions()).isEqualTo(VISIBLE);
        assertThat(query.args()).containsExactly(".2.%", ".2.%");
    }

    @Test
    void crossBranchAccessDoesNotLiftTheOtherFilters() {
        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);

        final Query query = search(SearchParameters.builder().firstname("Amina").build());

        assertThat(query.conditions())
                .startsWith(" where (o.hierarchy like ? or transferToOffice.hierarchy like ? or 1=1)  and ( c.firstname like ? )");
    }

    @Test
    void everyFilterIsBoundInTheOrderOfItsCondition() {
        final Query query = search(SearchParameters.builder().officeId(3L).externalId("EXT-1").name("Okello").status("active")
                .firstname("Amina").lastname("Grace").hierarchy(".2.4.").orphansOnly(true).legalForm(1).staffId(9L).build());

        assertThat(query.conditions().replaceAll("\\s+", " ").trim()).startsWith(VISIBLE.trim() + " and ( c.office_id = ? "
                + "and c.external_id like ? and c.display_name like ? and c.status_enum = 300 and c.firstname like ? "
                + "and c.lastname like ? and o.hierarchy like ? and c.id NOT IN (select client_id from m_group_client) "
                + "and c.legal_form_enum = ? and c.staff_id = ? )");
        assertThat(query.args()).containsExactly(".2.%", ".2.%", 3L, "EXT-1", "%Okello%", "Amina", "Grace", ".2.4.%", 1, 9L);
    }

    @Test
    void theListIsSortedAndPaged() {
        when(this.sqlGenerator.limit(25, 50)).thenReturn("LIMIT 25 OFFSET 50");

        final Query query = search(
                SearchParameters.builder().orderBy("displayName").sortOrder("DESC").limit(25).offset(50).build());

        verify(this.inputValidator).validate("client-order-by", "displayName");
        assertThat(query.conditions()).endsWith(" order by displayName DESC LIMIT 25 OFFSET 50");
    }

    @Test
    void withoutAnOffsetOnlyTheLimitApplies() {
        when(this.sqlGenerator.limit(25)).thenReturn("LIMIT 25");

        assertThat(search(SearchParameters.builder().limit(25).build()).conditions()).endsWith(" LIMIT 25");
    }

    // ---- a client row

    private static Map<String, Object> fullRow() {
        final Map<String, Object> row = new HashMap<>();
        for (String text : List.of("accountNo", "firstname", "middlename", "lastname", "fullname", "displayName", "externalId", "mobileNo",
                "emailAddress", "taxIdentificationNumber", "alternativeMobileNo", "alternativeEmailAddress", "officeName",
                "transferToOfficeName", "staffName", "savingsProductName", "titleValue", "nationalityValue", "customerRiskProfileValue",
                "maritalStatusValue", "clienttypeValue", "classificationValue", "constitutionValue", "mainBusinessLineValue", "incorpNo",
                "remarks", "submittedByUsername", "activatedByUsername", "closedByUsername", "customerClassCode", "customerClassName")) {
            row.put(text, "the " + text);
        }
        row.put("id", CLIENT_ID);
        row.put("statusEnum", 300);
        row.put("legalFormEnum", 2);
        row.put("genderId", 2);
        row.put("isStaff", true);
        long id = 100;
        for (String key : List.of("officeId", "transferToOfficeId", "staffId", "imageId", "savingsProductId", "savingsAccountId", "titleId",
                "nationalityCountryId", "customerRiskProfileId", "maritalStatusId", "clienttypeId", "classificationId", "constitutionId",
                "mainBusinessLineId", "subIndustryId", "customerClassId")) {
            row.put(key, id++);
        }
        row.put("dateOfBirth", Date.valueOf("1990-05-17"));
        row.put("submittedOnDate", Date.valueOf("2026-01-01"));
        row.put("activationDate", Date.valueOf("2026-01-02"));
        row.put("closedOnDate", Date.valueOf("2026-01-03"));
        row.put("incorpValidityTill", Date.valueOf("2030-01-01"));
        return row;
    }

    private static void assertReadsAFullRow(final Query query) throws SQLException {
        final RowStub row = new RowStub(fullRow());

        final ClientData client = query.mapper().mapRow(row.resultSet(), 0);

        for (String same : List.of("accountNo", "firstname", "middlename", "lastname", "fullname", "displayName", "mobileNo",
                "emailAddress", "taxIdentificationNumber", "alternativeMobileNo", "alternativeEmailAddress", "officeName",
                "transferToOfficeName", "staffName", "savingsProductName")) {
            assertThat(client).extracting(same).as(same).isEqualTo("the " + same);
        }
        assertThat(client).extracting("id", "externalId.value", "status.id", "active", "legalForm.id", "gender.id", "isStaff")
                .containsExactly(CLIENT_ID, "the externalId", 300L, true, 2L, 2L, true);
        assertThat(client).extracting("officeId", "transferToOfficeId", "staffId", "imageId", "savingsProductId", "savingsAccountId")
                .containsExactly(100L, 101L, 102L, 103L, 104L, 105L);
        assertThat(client).extracting("title.id", "nationality.id", "customerRiskProfile.id", "maritalStatus.id", "clientType.id",
                "clientClassification.id", "subIndustryId").containsExactly(106L, 107L, 108L, 109L, 110L, 111L, 114L);
        assertThat(client).extracting("title.name", "nationality.name", "customerRiskProfile.name", "maritalStatus.name", "clientType.name",
                "clientClassification.name").containsExactly("the titleValue", "the nationalityValue", "the customerRiskProfileValue",
                        "the maritalStatusValue", "the clienttypeValue", "the classificationValue");
        assertThat(client).extracting("customerClassId", "customerClass.id", "customerClass.classCode", "customerClass.className")
                .containsExactly(115L, 115L, "the customerClassCode", "the customerClassName");
        assertThat(client).extracting("dateOfBirth", "activationDate", "timeline.submittedOnDate", "timeline.activatedOnDate",
                "timeline.closedOnDate", "timeline.submittedByUsername", "timeline.activatedByUsername", "timeline.closedByUsername")
                .containsExactly(LocalDate.of(1990, 5, 17), LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2),
                        LocalDate.of(2026, 1, 3), "the submittedByUsername", "the activatedByUsername", "the closedByUsername");
        assertThat(client.getClientNonPersonDetails())
                .extracting("constitution.id", "mainBusinessLine.id", "incorpNumber", "incorpValidityTillDate", "remarks")
                .containsExactly(112L, 113L, "the incorpNo", LocalDate.of(2030, 1, 1), "the remarks");
        assertThat(row.columnsMissingFrom(query.sql())).isEmpty();
    }

    private static void assertReadsABareRow(final Query query) throws SQLException {
        final ClientData client = query.mapper().mapRow(new RowStub(Map.of("id", CLIENT_ID, "statusEnum", 100)).resultSet(), 0);

        assertThat(client.getId()).isEqualTo(CLIENT_ID);
        assertThat(client.getActive()).isFalse();
        assertThat(client).extracting("gender", "legalForm", "customerClassId", "customerClass", "staffId", "dateOfBirth")
                .containsOnlyNulls();
    }

    @Test
    void aClientInTheListIsReadWithEveryColumn() throws SQLException {
        final Query query = search(null);

        assertReadsAFullRow(query);
        assertReadsABareRow(query);
    }

    @Test
    void aMemberOfAGroupIsReadWithEveryColumn() throws SQLException {
        final Query query = membersOfGroup();

        assertReadsAFullRow(query);
        assertReadsABareRow(query);
    }

    // ---- group and centre members

    @Test
    void groupMembersAreLimitedToTheUsersOffices() {
        final Query query = membersOfGroup();

        assertThat(query.conditions()).isEqualTo(" where o.hierarchy like ? and pgc.group_id = ?");
        assertThat(query.args()).containsExactly(".2.%", GROUP_ID);
    }

    @Test
    void activeMembersAreFilteredByStatus() {
        final List<ClientData> ofGroup = List.of(ClientData.instance(1L, "Amina"));
        final List<ClientData> ofCentre = List.of(ClientData.instance(2L, "Musa"));
        when(this.jdbcTemplate.query(contains("pgc.group_id = ? and c.status_enum = ?"), anyMapper(), eq((Object) ".2.%"),
                eq((Object) GROUP_ID), eq((Object) 300))).thenReturn(ofGroup);
        assertThat(this.service.retrieveActiveClientMembersOfGroup(GROUP_ID)).isEqualTo(ofGroup);

        when(this.jdbcTemplate.query(matches("(?s)select distinct .* g\\.parent_id = \\? and c\\.status_enum = \\?"), anyMapper(),
                eq((Object) ".2.%"), eq((Object) GROUP_ID), eq((Object) 300))).thenReturn(ofCentre);
        assertThat(this.service.retrieveActiveClientMembersOfCenter(GROUP_ID)).isEqualTo(ofCentre);
    }

    // ---- lookups

    @Test
    void anOfficesClientsLeaveOutTheClosedOnes() throws SQLException {
        this.service.retrieveAllForLookupByOfficeId(3L);

        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<RowMapper<ClientData>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(sql.capture(), mapper.capture(), eq((Object) 3L), eq((Object) 600));
        assertThat(sql.getValue()).endsWith("where c.office_id = ? and c.status_enum != ?");
        final RowStub row = new RowStub(Map.of("id", CLIENT_ID, "displayName", "Amina", "officeId", 3L, "officeName", "Ntinda"));
        assertThat(mapper.getValue().mapRow(row.resultSet(), 0)).extracting("id", "displayName", "officeId", "officeName")
                .containsExactly(CLIENT_ID, "Amina", 3L, "Ntinda");
        assertThat(row.columnsMissingFrom(sql.getValue())).isEmpty();
    }

    @Test
    void extraLookupCriteriaAreCheckedBeforeTheyRun() {
        doThrow(new IllegalArgumentException("injection")).when(this.columnValidator).validateSqlInjection(anyString(), eq("1=1; DROP"));

        assertThrows(IllegalArgumentException.class, () -> this.service.retrieveAllForLookup("1=1; DROP"));
        verifyNoInteractions(this.jdbcTemplate);

        this.service.retrieveAllForLookup("c.status_enum = 300");
        verify(this.jdbcTemplate).query(endsWith(" and (c.status_enum = 300)"), anyMapper());
    }

    @Test
    void aClientIsFoundByAnIdentifier() throws SQLException {
        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<RowMapper<ClientData>> mapper = ArgumentCaptor.captor();
        final ClientData client = ClientData.instance(CLIENT_ID, "Amina");
        when(this.jdbcTemplate.queryForObject(anyString(), anyMapper(), eq((Object) 1L), eq((Object) "CM900"))).thenReturn(client)
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThat(this.service.retrieveClientByIdentifier(1L, "CM900")).isSameAs(client);
        verify(this.jdbcTemplate).queryForObject(sql.capture(), mapper.capture(), eq((Object) 1L), eq((Object) "CM900"));
        assertThat(this.service.retrieveClientByIdentifier(1L, "CM900")).isNull();

        final RowStub row = new RowStub(Map.of("id", CLIENT_ID, "accountNo", "000021", "displayName", "Amina", "officeId", 3L));
        assertThat(mapper.getValue().mapRow(row.resultSet(), 0)).extracting("id", "accountNo", "displayName", "officeId")
                .containsExactly(CLIENT_ID, "000021", "Amina", 3L);
        assertThat(row.columnsMissingFrom(sql.getValue())).isEmpty();
    }

    @Test
    void aTransferProposalMayNotExist() {
        final LocalDate proposed = LocalDate.of(2026, 12, 1);
        when(this.jdbcTemplate.queryForObject(contains("proposed_transfer_date"), eq(LocalDate.class), eq((Object) CLIENT_ID)))
                .thenReturn(proposed).thenThrow(new EmptyResultDataAccessException(1));

        assertThat(this.service.retrieveClientTransferProposalDate(CLIENT_ID)).isEqualTo(proposed);
        assertThat(this.service.retrieveClientTransferProposalDate(CLIENT_ID)).isNull();
    }

    @Test
    void narrationsComeFromTheirCode() {
        final List<CodeValueData> reasons = List.of(CodeValueData.instance(1L, "Moved away"));
        when(this.codeValues.retrieveCodeValuesByCode("ClientClosureReason")).thenReturn(reasons);

        assertThat(this.service.retrieveAllNarrations("ClientClosureReason").getNarrations()).isEqualTo(reasons);
    }

    // ---- one client

    @Test
    void aCompanyIsReadWithItsDetailsCollateralAndGroups() throws SQLException {
        final Client client = mock(Client.class);
        when(this.clients.getClientByClientIdAndHierarchy(CLIENT_ID, ".2.%")).thenReturn(client);
        when(this.clientMapper.map(client)).thenReturn(ClientData.lookup(CLIENT_ID, "Okello Ltd", 3L, "Ntinda"));
        final CodeValue constitution = mock(CodeValue.class);
        when(constitution.getId()).thenReturn(7L);
        when(constitution.getLabel()).thenReturn("Limited company");
        final ClientNonPerson company = mock(ClientNonPerson.class);
        when(company.getConstitution()).thenReturn(constitution);
        when(company.getIncorpNumber()).thenReturn("INC-1");
        when(this.nonPersons.findOneByClientId(CLIENT_ID)).thenReturn(company);
        final CollateralManagementDomain land = mock(CollateralManagementDomain.class);
        when(land.getName()).thenReturn("Land");
        final ClientCollateralManagement collateral = mock(ClientCollateralManagement.class);
        when(collateral.getCollaterals()).thenReturn(land);
        when(collateral.getTotal()).thenReturn(BigDecimal.TEN);
        when(collateral.getTotalCollateral(BigDecimal.TEN)).thenReturn(BigDecimal.ONE);
        when(this.collaterals.getCollateralsPerClient(CLIENT_ID)).thenReturn(List.of(collateral));
        final ArgumentCaptor<RowMapper<GroupGeneralData>> mapper = ArgumentCaptor.captor();
        final GroupGeneralData group = GroupGeneralData.lookup(GROUP_ID, "G1", "Traders");
        when(this.jdbcTemplate.query(contains("JOIN m_group_client"), mapper.capture(), anyLong())).thenReturn(List.of(group));

        final ClientData data = this.service.retrieveOne(CLIENT_ID);

        assertThat(data.getClientNonPersonDetails()).extracting("constitution.id", "constitution.name", "incorpNumber", "mainBusinessLine")
                .containsExactly(7L, "Limited company", "INC-1", null);
        assertThat(data.getGroups()).containsExactly(group);
        assertThat(data.getClientCollateralManagements()).hasSize(1).first().extracting("name", "total", "totalCollateral")
                .containsExactly("Land", BigDecimal.TEN, BigDecimal.ONE);
        assertThat(mapper.getValue().mapRow(new RowStub(Map.of("groupId", GROUP_ID, "groupName", "Traders")).resultSet(), 0))
                .extracting("id", "name").containsExactly(GROUP_ID, "Traders");
    }
}
