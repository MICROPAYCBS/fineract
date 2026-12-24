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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.data.ClientFamilyMembersData;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.portfolio.client.exception.FamilyMemberNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Reading a client's family members, always by the client they belong to, and the options to choose from. */
@ExtendWith(MockitoExtension.class)
class MicropayClientFamilyMembersReadPlatformServiceImplTest {

    private static final long CLIENT_ID = 21L;
    private static final long MEMBER_ID = 501L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private CodeValueReadPlatformService codeValues;
    @Mock
    private ClientRepositoryWrapper clients;

    private MicropayClientFamilyMembersReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        this.service = new MicropayClientFamilyMembersReadPlatformServiceImpl(this.context, this.jdbcTemplate, this.codeValues,
                this.clients);
        lenient().when(this.context.officeHierarchy()).thenReturn(".2.");
    }

    @Test
    void theMembersOfOneClientAreRead() {
        final List<ClientFamilyMembersData> members = List.of(ClientFamilyMembersData.builder().id(MEMBER_ID).build());
        when(this.jdbcTemplate.query(endsWith("where fmb.client_id=?"), ArgumentMatchers.<RowMapper<ClientFamilyMembersData>>any(),
                eq((Object) CLIENT_ID))).thenReturn(members);

        assertThat(this.service.getClientFamilyMembers(CLIENT_ID)).isSameAs(members);
    }

    @Test
    void aRowIsReadWithItsContactDetails() throws SQLException {
        this.service.getClientFamilyMembers(CLIENT_ID);
        final ArgumentCaptor<RowMapper<ClientFamilyMembersData>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(contains("FROM m_family_members"), mapper.capture(), eq((Object) CLIENT_ID));
        final ResultSet rs = mock(ResultSet.class);
        when(rs.getLong(any(String.class))).thenReturn(0L);
        when(rs.getLong("id")).thenReturn(MEMBER_ID);
        when(rs.getLong("clientId")).thenReturn(CLIENT_ID);
        when(rs.getLong("age")).thenReturn(36L);
        when(rs.getLong("relationshipId")).thenReturn(1L);
        when(rs.getBoolean("isDependent")).thenReturn(true);
        when(rs.getString(any(String.class))).thenAnswer(call -> "the " + call.getArgument(0));
        when(rs.getDate("dateOfBirth")).thenReturn(Date.valueOf("1990-05-17"));

        final ClientFamilyMembersData member = mapper.getValue().mapRow(rs, 0);

        assertThat(member.getId()).isEqualTo(MEMBER_ID);
        assertThat(member.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(member.getFirstName()).isEqualTo("the firstName");
        assertThat(member.getMiddleName()).isEqualTo("the middleName");
        assertThat(member.getLastName()).isEqualTo("the lastName");
        assertThat(member.getQualification()).isEqualTo("the qualification");
        assertThat(member.getMobileNumber()).isEqualTo("the mobileNumber");
        assertThat(member.getEmailAddress()).isEqualTo("the emailAddress");
        assertThat(member.getAddress()).isEqualTo("the address");
        assertThat(member.getAge()).isEqualTo(36L);
        assertThat(member.getIsDependent()).isTrue();
        assertThat(member.getRelationshipId()).isEqualTo(1L);
        assertThat(member.getRelationship()).isEqualTo("the relationship");
        assertThat(member.getMaritalStatus()).isEqualTo("the maritalStatus");
        assertThat(member.getGender()).isEqualTo("the gender");
        assertThat(member.getProfession()).isEqualTo("the profession");
        assertThat(member.getDateOfBirth()).isEqualTo(LocalDate.of(1990, 5, 17));
    }

    @Test
    void aMemberIsLookedUpWithinItsClient() {
        final ClientFamilyMembersData member = ClientFamilyMembersData.builder().id(MEMBER_ID).build();
        when(this.jdbcTemplate.queryForObject(contains("where fmb.client_id=? and fmb.id=?"),
                ArgumentMatchers.<RowMapper<ClientFamilyMembersData>>any(), eq((Object) CLIENT_ID), eq((Object) MEMBER_ID)))
                .thenReturn(member).thenThrow(new EmptyResultDataAccessException(1));

        assertThat(this.service.getClientFamilyMember(CLIENT_ID, MEMBER_ID)).isSameAs(member);
        assertThrows(FamilyMemberNotFoundException.class, () -> this.service.getClientFamilyMember(CLIENT_ID, MEMBER_ID));
    }

    @Test
    void membersOfAClientTheUserMayNotOpenAreNotRead() {
        when(this.clients.getClientByClientIdAndHierarchy(CLIENT_ID, ".2.%")).thenThrow(new ClientNotFoundException(CLIENT_ID));

        assertThrows(ClientNotFoundException.class, () -> this.service.getClientFamilyMembers(CLIENT_ID));
        assertThrows(ClientNotFoundException.class, () -> this.service.getClientFamilyMember(CLIENT_ID, MEMBER_ID));

        verifyNoInteractions(this.jdbcTemplate);
    }

    @Test
    void theOptionsComeFromTheirCodes() {
        final CodeValueData married = mock(CodeValueData.class);
        final CodeValueData female = mock(CodeValueData.class);
        final CodeValueData spouse = mock(CodeValueData.class);
        final CodeValueData teacher = mock(CodeValueData.class);
        when(this.codeValues.retrieveCodeValuesByCode("MARITAL STATUS")).thenReturn(List.of(married));
        when(this.codeValues.retrieveCodeValuesByCode("Gender")).thenReturn(List.of(female));
        when(this.codeValues.retrieveCodeValuesByCode("RELATIONSHIP")).thenReturn(List.of(spouse));
        when(this.codeValues.retrieveCodeValuesByCode("PROFESSION")).thenReturn(List.of(teacher));

        final ClientFamilyMembersData template = this.service.retrieveTemplate();

        assertThat(template.getMaritalStatusIdOptions()).containsExactly(married);
        assertThat(template.getGenderIdOptions()).containsExactly(female);
        assertThat(template.getRelationshipIdOptions()).containsExactly(spouse);
        assertThat(template.getProfessionIdOptions()).containsExactly(teacher);
    }
}
