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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.data.ClientIdentifierData;
import org.apache.fineract.portfolio.client.exception.ClientIdentifierNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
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

/** Reading a client's identifiers: only within the user's offices, unless the user may see other branches' clients. */
@ExtendWith(MockitoExtension.class)
class MicropayClientIdentifierReadPlatformServiceImplTest {

    private static final long CLIENT_ID = 21L;
    private static final long IDENTIFIER_ID = 5L;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CrossBranchClientAccessReadService crossBranch;

    private MicropayClientIdentifierReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        this.service = new MicropayClientIdentifierReadPlatformServiceImpl(this.jdbcTemplate, this.context, this.crossBranch);
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".2.");
        final AppUser user = mock(AppUser.class);
        when(user.getOffice()).thenReturn(office);
        when(this.context.authenticatedUser()).thenReturn(user);
    }

    private static RowMapper<ClientIdentifierData> anyMapper() {
        return ArgumentMatchers.any();
    }

    private String listSql(final ArgumentCaptor<Object[]> args) {
        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(sql.capture(), anyMapper(), args.capture());
        return sql.getValue();
    }

    @Test
    void identifiersAreLimitedToTheUsersOffices() {
        this.service.retrieveClientIdentifiers(CLIENT_ID);

        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        assertThat(listSql(args)).contains("and ci.client_id = ? and (o.hierarchy like ? ) order by ci.id").doesNotContain("1=1");
        assertThat(args.getValue()).containsExactly(CLIENT_ID, ".2.%");
    }

    @Test
    void crossBranchAccessLiftsOnlyTheOfficeLimit() {
        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);

        this.service.retrieveClientIdentifiers(CLIENT_ID);

        // The condition must stay inside the brackets, or every client's identifiers would be returned.
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        assertThat(listSql(args)).contains("and ci.client_id = ? and (o.hierarchy like ?  or 1=1) order by ci.id");
    }

    @Test
    void oneIdentifierIsLookedUpWithinItsClientAndOffices() {
        final ClientIdentifierData identifier = ClientIdentifierData.singleItem(IDENTIFIER_ID, CLIENT_ID, null, "CM900", null, null, null,
                null);
        when(this.jdbcTemplate.queryForObject(anyString(), anyMapper(), any(Object[].class))).thenReturn(identifier)
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThat(this.service.retrieveClientIdentifier(CLIENT_ID, IDENTIFIER_ID)).isSameAs(identifier);

        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForObject(sql.capture(), anyMapper(), args.capture());
        assertThat(sql.getValue()).endsWith("and ci.client_id = ? and (o.hierarchy like ? ) and ci.id = ?");
        assertThat(args.getValue()).containsExactly(CLIENT_ID, ".2.%", IDENTIFIER_ID);

        assertThrows(ClientIdentifierNotFoundException.class, () -> this.service.retrieveClientIdentifier(CLIENT_ID, IDENTIFIER_ID));
    }

    @Test
    void aRowIsReadWithItsDatesAndStatus() throws SQLException {
        this.service.retrieveClientIdentifiers(CLIENT_ID);
        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<RowMapper<ClientIdentifierData>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(sql.capture(), mapper.capture(), any(Object[].class));
        final RowStub row = new RowStub(Map.of("id", IDENTIFIER_ID, "clientId", CLIENT_ID, "documentTypeId", 1L, "documentType",
                "National ID", "documentKey", "CM900", "description", "Seen", "status", 200, "issuanceDate", Date.valueOf("2020-01-02"),
                "expiryDate", Date.valueOf("2030-01-02")));

        final ClientIdentifierData identifier = mapper.getValue().mapRow(row.resultSet(), 0);

        assertThat(identifier).extracting("id", "clientId", "documentKey", "description", "status", "issuanceDate", "expiryDate")
                .isEqualTo(List.of(IDENTIFIER_ID, CLIENT_ID, "CM900", "Seen", "clientIdentifierStatusType.active", LocalDate.of(2020, 1, 2),
                        LocalDate.of(2030, 1, 2)));
        assertThat(identifier).extracting("documentType.id", "documentType.name").containsExactly(1L, "National ID");
        assertThat(row.columnsMissingFrom(sql.getValue())).isEmpty();
    }
}
