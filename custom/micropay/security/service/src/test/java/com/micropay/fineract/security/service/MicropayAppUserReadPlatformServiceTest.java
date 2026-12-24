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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.useradministration.data.AppUserData;
import org.apache.fineract.useradministration.data.RoleData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.exception.UserNotFoundException;
import org.apache.fineract.useradministration.service.RoleReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class MicropayAppUserReadPlatformServiceTest {

    private static final long USER_ID = 20L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private OfficeReadPlatformService offices;
    @Mock
    private RoleReadPlatformService roles;
    @Mock
    private AppUserRepository users;

    @InjectMocks
    private MicropayAppUserReadPlatformServiceImpl service;

    @Mock
    private AppUser caller;
    @Mock
    private AppUser user;

    @BeforeEach
    void setUp() {
        final Office own = office(".2.");
        lenient().when(this.context.authenticatedUser()).thenReturn(this.caller);
        lenient().when(this.caller.getOffice()).thenReturn(own);
        lenient().when(this.users.findById(USER_ID)).thenReturn(Optional.of(this.user));
    }

    @Test
    void usersAreListedForTheCallersOfficesOnly() {
        this.service.retrieveAllUsers();
        this.service.retrieveSearchTemplate();

        verify(this.jdbcTemplate).query(contains("u.email"), any(RowMapper.class), eq(".2.%"));
        verify(this.jdbcTemplate).query(contains("select  u.id as id, u.username as username from"), any(RowMapper.class), eq(".2.%"));
    }

    @Test
    void aUserIsShownWithTheRolesTheyHaveAndCouldHave() {
        final Role teller = mock(Role.class);
        final RoleData held = new RoleData(3L, "Teller", "Teller", false);
        final RoleData other = new RoleData(4L, "Manager", "Manager", false);
        when(teller.toData()).thenReturn(held);
        when(this.roles.retrieveAll()).thenReturn(new ArrayList<>(List.of(held, other)));
        final Office below = office(".2.5.");
        when(this.user.getOffice()).thenReturn(below);
        when(this.user.getRoles()).thenReturn(Set.of(teller));
        when(this.user.isTotpEnabled()).thenReturn(true);

        final AppUserData shown = this.service.retrieveUser(USER_ID);

        assertThat(shown).extracting("selectedRoles").isEqualTo(List.of(held));
        assertThat(shown).extracting("availableRoles").isEqualTo(List.of(other));
        assertThat(shown).extracting("totpEnabled").isEqualTo(true);
    }

    @Test
    void aUserOfAnotherOfficeOrDeletedIsNotFound() {
        final Office elsewhere = office(".6.");
        when(this.user.getOffice()).thenReturn(elsewhere);
        assertThatThrownBy(() -> this.service.retrieveUser(USER_ID)).isInstanceOf(UserNotFoundException.class);

        when(this.user.isDeleted()).thenReturn(true);
        assertThatThrownBy(() -> this.service.retrieveUser(USER_ID)).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void aUsernameIsTakenWhenAnyUserHasIt() {
        when(this.jdbcTemplate.queryForObject(any(String.class), eq(Integer.class), eq("jane"))).thenReturn(1);
        when(this.jdbcTemplate.queryForObject(any(String.class), eq(Integer.class), eq("paul"))).thenReturn(0);

        assertThat(this.service.isUsernameExist("jane")).isTrue();
        assertThat(this.service.isUsernameExist("paul")).isFalse();
    }

    private static Office office(final String hierarchy) {
        final Office office = mock(Office.class);
        lenient().when(office.getHierarchy()).thenReturn(hierarchy);
        return office;
    }
}
