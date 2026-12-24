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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.command.PermissionsCommand;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.PermissionRepository;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.apache.fineract.useradministration.exception.PermissionNotFoundException;
import org.apache.fineract.useradministration.serialization.PermissionsCommandFromApiJsonDeserializer;
import org.apache.fineract.useradministration.service.RoleDataValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MicropayRoleWritePlatformServiceTest {

    private static final long ROLE_ID = 3L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private RoleRepository roles;
    @Mock
    private PermissionRepository permissions;
    @Mock
    private RoleDataValidator validator;
    @Mock
    private PermissionsCommandFromApiJsonDeserializer deserializer;
    @Mock
    private JsonCommand command;
    @Mock
    private AppUser caller;

    private final Permission approveLoan = new Permission("loan", "LOAN", "APPROVE");
    private final Permission updateUser = new Permission("authorisation", "USER", "UPDATE");
    private final Role role = role(ROLE_ID);
    private MicropayRoleWritePlatformServiceJpaRepositoryImpl service;

    @BeforeEach
    void setUp() {
        this.service = new MicropayRoleWritePlatformServiceJpaRepositoryImpl(this.context, this.roles, this.permissions, this.validator,
                this.deserializer);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.caller);
        lenient().when(this.roles.findById(ROLE_ID)).thenReturn(Optional.of(this.role));
        lenient().when(this.permissions.findAll()).thenReturn(List.of(this.approveLoan, this.updateUser));
        lenient().when(this.caller.getRoles()).thenReturn(Set.of(role(9L)));
    }

    @ParameterizedTest
    @CsvSource({ "FUNCTIONS,ALL,true", "SUPER_USER,CHECKER,true", "TWOFACTOR,BYPASS,true", "USER,CREATE,true", "USER,RESETTOTP,true",
            "USER_CHECKER,CREATE,true", "SUPER_USER,REPORTING,false", "ROLE,PERMISSIONS,true", "PERMISSION,UPDATE,true", "USER,READ,false",
            "ROLE,READ,false", "LOAN,APPROVE,false", "CLIENT,CREATE,false" })
    void onlyPermissionsThatLeadToFullAccessAreProtected(final String entity, final String action, final boolean expected) {
        assertThat(MicropayUserAccessRules.isProtected(new Permission("any", entity, action))).isEqualTo(expected);
    }

    @Test
    void anAdministratorAddsAnOrdinaryPermissionTheyDoNotHold() {
        selecting("APPROVE_LOAN", true);

        final Map<String, Object> changes = this.service.updateRolePermissions(ROLE_ID, this.command).getChanges();

        assertThat(this.role.hasPermissionTo("APPROVE_LOAN")).isTrue();
        assertThat(changes).containsEntry("permissions", Map.of("APPROVE_LOAN", true));
        verify(this.roles).saveAndFlush(this.role);
    }

    @Test
    void aPermissionCanBeRemovedAndIsFoundInAnyCase() {
        this.role.updatePermission(this.approveLoan, true);
        selecting("approve_loan", false);

        this.service.updateRolePermissions(ROLE_ID, this.command);

        assertThat(this.role.getPermissions()).isEmpty();
        verify(this.roles).saveAndFlush(this.role);
    }

    @Test
    void nothingIsSavedWhenNothingChanges() {
        this.role.updatePermission(this.approveLoan, true);
        selecting("APPROVE_LOAN", true);

        this.service.updateRolePermissions(ROLE_ID, this.command);

        verify(this.roles, never()).saveAndFlush(any());
    }

    @Test
    void anUnknownPermissionIsRefused() {
        selecting("NO_SUCH", true);

        assertThatThrownBy(() -> this.service.updateRolePermissions(ROLE_ID, this.command)).isInstanceOf(PermissionNotFoundException.class);
    }

    @Test
    void aProtectedPermissionNeedsAllFunctions() {
        selecting("UPDATE_USER", true);

        assertThatThrownBy(() -> this.service.updateRolePermissions(ROLE_ID, this.command)).isInstanceOf(NoAuthorizationException.class);
        verify(this.roles, never()).saveAndFlush(any());

        when(this.caller.hasAnyPermission("ALL_FUNCTIONS")).thenReturn(true);
        this.service.updateRolePermissions(ROLE_ID, this.command);
        assertThat(this.role.hasPermissionTo("UPDATE_USER")).isTrue();
    }

    @Test
    void nobodyAddsPermissionsToARoleTheyHold() {
        when(this.caller.getRoles()).thenReturn(Set.of(this.role));
        selecting("APPROVE_LOAN", true);

        assertThatThrownBy(() -> this.service.updateRolePermissions(ROLE_ID, this.command)).isInstanceOf(NoAuthorizationException.class);
        assertThat(this.role.getPermissions()).isEmpty();
    }

    @Test
    void aProtectedRoleCannotBeChangedWithoutAllFunctions() {
        this.role.updatePermission(this.updateUser, true);

        assertThatThrownBy(() -> this.service.updateRole(ROLE_ID, this.command)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.updateRolePermissions(ROLE_ID, this.command)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.enableRole(ROLE_ID)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.disableRole(ROLE_ID)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.deleteRole(ROLE_ID)).isInstanceOf(NoAuthorizationException.class);
        verify(this.roles, never()).saveAndFlush(any());
        verify(this.roles, never()).delete(any(Role.class));
    }

    @Test
    void anOrdinaryRoleCanStillBeDisabledEnabledAndDeleted() {
        this.service.disableRole(ROLE_ID);
        assertThat(this.role.isDisabled()).isTrue();
        this.service.enableRole(ROLE_ID);
        assertThat(this.role.isDisabled()).isFalse();
        this.service.deleteRole(ROLE_ID);
        verify(this.roles).delete(this.role);
    }

    private void selecting(final String code, final boolean selected) {
        when(this.deserializer.commandFromApiJson(any())).thenReturn(new PermissionsCommand(Map.of(code, selected)));
    }

    private static Role role(final long id) {
        final Role role = new Role("Role " + id, "Role " + id);
        role.setId(id);
        return role;
    }
}
