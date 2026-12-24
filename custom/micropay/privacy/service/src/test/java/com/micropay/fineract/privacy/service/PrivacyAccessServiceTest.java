/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

/** Who sees clients' personal data in full, and which clients are in a user's reach. */
@ExtendWith(MockitoExtension.class)
class PrivacyAccessServiceTest {

    private static final long CLIENT_ID = 21L;
    private static final long USER_ID = 7L;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private AppUser user;

    private PrivacyAccessService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        this.service = new PrivacyAccessService(this.jdbcTemplate);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void permissions(final String... held) {
        final Set<String> codes = Set.of(held);
        when(this.user.hasNotPermissionForAnyOf(any(String[].class)))
                .thenAnswer(call -> Arrays.stream(call.getArguments()).noneMatch(codes::contains));
    }

    @Test
    void readingEverythingIsNotEnoughToSeePersonalData() {
        permissions("ALL_FUNCTIONS_READ");
        assertThat(this.service.seesAllPersonalData(this.user)).isFalse();
        permissions("READ_CLIENTPII");
        assertThat(this.service.seesAllPersonalData(this.user)).isTrue();
        permissions("ALL_FUNCTIONS");
        assertThat(this.service.seesAllPersonalData(this.user)).isTrue();
        assertThat(this.service.seesAllPersonalData(null)).isFalse();
    }

    @Test
    void aRevealInForceShowsTheClient() {
        permissions();
        when(this.user.getId()).thenReturn(USER_ID);
        when(this.jdbcTemplate.queryForList(contains("expires_on_utc > ?"), eq(Timestamp.class), eq((Object) USER_ID),
                eq((Object) CLIENT_ID), any())).thenReturn(List.of(Timestamp.valueOf("2026-12-23 10:05:00")))
                .thenReturn(List.of(Timestamp.valueOf("2026-12-23 10:05:00")))
                // MAX() of no rows is one null row
                .thenReturn(Collections.singletonList(null));

        assertThat(this.service.revealedUntil(USER_ID, CLIENT_ID)).isEqualTo(LocalDateTime.of(2026, 12, 23, 10, 5));
        assertThat(this.service.seesClient(this.user, CLIENT_ID)).isTrue();
        assertThat(this.service.seesClient(this.user, CLIENT_ID)).isFalse();
    }

    @Test
    void withoutAUserOrClientNothingIsRevealed() {
        assertThat(this.service.revealedUntil(null, CLIENT_ID)).isNull();
        assertThat(this.service.revealedUntil(USER_ID, null)).isNull();
        assertThat(this.service.seesClient(null, CLIENT_ID)).isFalse();
        assertThat(this.service.revealedClients(null, List.of(CLIENT_ID))).isEmpty();
        assertThat(this.service.revealedClients(USER_ID, null)).isEmpty();
        assertThat(this.service.revealedClients(USER_ID, List.of())).isEmpty();
        verifyNoInteractions(this.jdbcTemplate);
    }

    @Test
    void revealedClientsAreLookedUpTogether() {
        when(this.jdbcTemplate.queryForList(contains("client_id IN (?,?)"), eq(Long.class), any(Object[].class)))
                .thenReturn(List.of(CLIENT_ID));

        assertThat(this.service.revealedClients(USER_ID, List.of(CLIENT_ID, 22L, CLIENT_ID))).containsExactly(CLIENT_ID);

        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForList(any(String.class), eq(Long.class), args.capture());
        assertThat(args.getValue()).hasSize(4).startsWith(USER_ID).endsWith(CLIENT_ID, 22L);
    }

    @Test
    void aLongListIsCappedSoTheRestStaysMasked() {
        this.service.revealedClients(USER_ID, LongStream.rangeClosed(1, 1200).boxed().toList());

        final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(this.jdbcTemplate).queryForList(any(String.class), eq(Long.class), args.capture());
        assertThat(args.getValue()).hasSize(1002);
    }

    @Test
    void aClientMustBeInTheUsersOfficeOrBelow() {
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".2.");
        when(this.user.getOffice()).thenReturn(office);
        when(this.jdbcTemplate.queryForList(contains("o.hierarchy LIKE ?"), eq(Long.class), eq((Object) CLIENT_ID), eq((Object) ".2.%")))
                .thenReturn(List.of(CLIENT_ID)).thenReturn(List.of());

        this.service.requireClientInScope(this.user, CLIENT_ID);
        assertThrows(ClientNotFoundException.class, () -> this.service.requireClientInScope(this.user, CLIENT_ID));
    }

    @Test
    void identifiersAndDatatablesLeadToTheirClient() {
        when(this.jdbcTemplate.queryForList(contains("FROM m_client_identifier"), eq(Long.class), eq((Object) 5L)))
                .thenReturn(List.of(CLIENT_ID)).thenReturn(List.of());
        assertThat(this.service.clientOfIdentifier(5L)).isEqualTo(CLIENT_ID);
        assertThat(this.service.clientOfIdentifier(5L)).isNull();

        when(this.jdbcTemplate.queryForList(contains("FROM x_registered_table"), eq(String.class), eq((Object) "extra")))
                .thenReturn(List.of("M_CLIENT")).thenReturn(List.of("m_loan")).thenReturn(List.of());
        assertThat(this.service.isClientDatatable("extra")).isTrue();
        assertThat(this.service.isClientDatatable("extra")).isFalse();
        assertThat(this.service.isClientDatatable("extra")).isFalse();
    }
}
