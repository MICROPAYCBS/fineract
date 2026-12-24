/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.PermissionRepository;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.apache.fineract.useradministration.exception.PermissionNotFoundException;
import org.apache.fineract.useradministration.exception.RoleNotFoundException;
import org.apache.fineract.useradministration.serialization.PermissionsCommandFromApiJsonDeserializer;
import org.apache.fineract.useradministration.service.RoleDataValidator;
import org.apache.fineract.useradministration.service.RoleWritePlatformServiceJpaRepositoryImpl;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies {@link MicropayUserAccessRules} to role changes. Upstream lets a user add only permissions they hold; here an
 * administrator may add any ordinary permission, but only a holder of ALL_FUNCTIONS may touch a protected one or a role
 * that has one.
 */
@Service
public class MicropayRoleWritePlatformServiceJpaRepositoryImpl extends RoleWritePlatformServiceJpaRepositoryImpl {

    private final PlatformSecurityContext context;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final PermissionsCommandFromApiJsonDeserializer permissionsDeserializer;

    public MicropayRoleWritePlatformServiceJpaRepositoryImpl(final PlatformSecurityContext context, final RoleRepository roleRepository,
            final PermissionRepository permissionRepository, final RoleDataValidator roleDataValidator,
            final PermissionsCommandFromApiJsonDeserializer permissionsDeserializer) {
        super(context, roleRepository, permissionRepository, roleDataValidator, permissionsDeserializer);
        this.context = context;
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.permissionsDeserializer = permissionsDeserializer;
    }

    @Override
    @Transactional
    @Caching(evict = { @CacheEvict(value = "users", allEntries = true), @CacheEvict(value = "usersByUsername", allEntries = true) })
    public CommandProcessingResult updateRole(final Long roleId, final JsonCommand command) {
        requireMayManage(roleId);
        return super.updateRole(roleId, command);
    }

    @Override
    @Transactional
    @Caching(evict = { @CacheEvict(value = "users", allEntries = true), @CacheEvict(value = "usersByUsername", allEntries = true) })
    public CommandProcessingResult updateRolePermissions(final Long roleId, final JsonCommand command) {
        final AppUser currentUser = this.context.authenticatedUser();
        final Role role = requireMayManage(roleId);
        final Collection<Permission> allPermissions = this.permissionRepository.findAll();

        final Map<String, Boolean> changedPermissions = new HashMap<>();
        this.permissionsDeserializer.commandFromApiJson(command.json()).getPermissions().forEach((code, isSelected) -> {
            final Permission permission = findByCode(allPermissions, code);
            if (isSelected && !role.hasPermissionTo(permission.getCode())) {
                MicropayUserAccessRules.requireMayAdd(currentUser, permission, role);
            }
            if (role.updatePermission(permission, isSelected)) {
                changedPermissions.put(code, isSelected);
            }
        });

        final Map<String, Object> changes = new HashMap<>();
        if (!changedPermissions.isEmpty()) {
            changes.put("permissions", changedPermissions);
            this.roleRepository.saveAndFlush(role);
        }
        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(roleId) //
                .with(changes) //
                .build();
    }

    @Override
    @Transactional
    public CommandProcessingResult deleteRole(final Long roleId) {
        requireMayManage(roleId);
        return super.deleteRole(roleId);
    }

    @Override
    @Transactional
    public CommandProcessingResult disableRole(final Long roleId) {
        requireMayManage(roleId);
        return super.disableRole(roleId);
    }

    @Override
    @Transactional
    public CommandProcessingResult enableRole(final Long roleId) {
        requireMayManage(roleId);
        return super.enableRole(roleId);
    }

    private Role requireMayManage(final Long roleId) {
        final Role role = this.roleRepository.findById(roleId).orElseThrow(() -> new RoleNotFoundException(roleId));
        MicropayUserAccessRules.requireMayManage(this.context.authenticatedUser(), role);
        return role;
    }

    /** An exact match first, as codes may differ only in case. */
    private static Permission findByCode(final Collection<Permission> permissions, final String code) {
        return permissions.stream().filter(permission -> permission.getCode().equals(code)).findFirst()
                .or(() -> permissions.stream().filter(permission -> permission.hasCode(code)).findFirst())
                .orElseThrow(() -> new PermissionNotFoundException(code));
    }
}
