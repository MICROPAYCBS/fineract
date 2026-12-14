/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.useradministration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.PermissionRepository;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.apache.fineract.useradministration.serialization.PermissionsCommandFromApiJsonDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;

@ExtendWith(MockitoExtension.class)
class RoleWritePlatformServiceJpaRepositoryImplDuplicateNameTest {

    private static final String ROLE_NAME = "Test";

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private RoleDataValidator roleDataValidator;

    private RoleWritePlatformServiceJpaRepositoryImpl underTest;
    private JsonCommand command;

    @BeforeEach
    void setUp() {
        underTest = new RoleWritePlatformServiceJpaRepositoryImpl(context, roleRepository, mock(PermissionRepository.class),
                roleDataValidator, mock(PermissionsCommandFromApiJsonDeserializer.class));
        command = mock(JsonCommand.class);
        when(command.json()).thenReturn("{\"name\":\"Test\",\"description\":\"A test role\"}");
        when(command.stringValueOfParameterNamed("name")).thenReturn(ROLE_NAME);
        lenient().when(command.stringValueOfParameterNamed("description")).thenReturn("A test role");
    }

    @Test
    void createRoleMapsPostgreSqlDuplicateNameToDataIntegrityException() {
        when(roleRepository.saveAndFlush(any(Role.class))).thenThrow(duplicateKey("m_role_name_key"));

        final PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> underTest.createRole(command));

        assertDuplicateName(exception);
    }

    @Test
    void createRoleMapsMySqlDuplicateNameToDataIntegrityException() {
        when(roleRepository.saveAndFlush(any(Role.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry 'Test' for key 'unq_name'"));

        final PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> underTest.createRole(command));

        assertDuplicateName(exception);
    }

    @Test
    void updateRoleMapsPostgreSqlDuplicateNameToDataIntegrityException() {
        final Role existing = new Role("Existing", "A test role");
        when(roleRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(command.isChangeInStringParameterNamed("name", "Existing")).thenReturn(true);
        when(roleRepository.saveAndFlush(any(Role.class))).thenThrow(duplicateKey("m_role_name_key"));

        final PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> underTest.updateRole(7L, command));

        assertDuplicateName(exception);
    }

    private static void assertDuplicateName(final PlatformDataIntegrityException exception) {
        assertEquals("error.msg.role.duplicate.name", exception.getGlobalisationMessageCode());
        assertEquals("Role with name `Test` already exists", exception.getDefaultUserMessage());
        assertEquals("name", exception.getParameterName());
    }

    private static JpaSystemException duplicateKey(final String constraintName) {
        final String message = "ERROR: duplicate key value violates unique constraint \"" + constraintName
                + "\"\n  Detail: Key (name)=(Test) already exists.";
        return new JpaSystemException(new RuntimeException(message));
    }
}
