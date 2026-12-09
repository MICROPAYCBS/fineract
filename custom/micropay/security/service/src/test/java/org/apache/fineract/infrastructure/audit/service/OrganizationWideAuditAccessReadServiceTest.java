/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import org.apache.fineract.infrastructure.audit.api.OrganizationWideAuditConstants;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrganizationWideAuditAccessReadServiceTest {

    @Mock
    private MicropayConfigurationService configurationDomainService;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private AppUser appUser;

    private OrganizationWideAuditAccessReadServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrganizationWideAuditAccessReadServiceImpl(configurationDomainService, context);
    }

    @Test
    void returnsFalseWhenConfigDisabled() {
        when(configurationDomainService.isOrganizationWideAuditViewEnabled()).thenReturn(false);

        assertThat(service.isOrganizationWideAuditViewEnabledForCurrentUser()).isFalse();
    }

    @Test
    void returnsFalseWhenUserCannotReadAudits() {
        when(context.authenticatedUser()).thenReturn(appUser);
        when(configurationDomainService.isOrganizationWideAuditViewEnabled()).thenReturn(true);
        when(appUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_AUDIT")).thenReturn(true);

        assertThat(service.isOrganizationWideAuditViewEnabledForCurrentUser()).isFalse();
    }

    @Test
    void returnsFalseWhenOrgWidePermissionMissing() {
        when(context.authenticatedUser()).thenReturn(appUser);
        when(configurationDomainService.isOrganizationWideAuditViewEnabled()).thenReturn(true);
        when(appUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_AUDIT")).thenReturn(false);
        when(appUser.hasSpecificPermissionTo(OrganizationWideAuditConstants.VIEW_ORGANIZATION_AUDIT_PERMISSION)).thenReturn(false);

        assertThat(service.isOrganizationWideAuditViewEnabledForCurrentUser()).isFalse();
    }

    @Test
    void returnsTrueWhenConfigEnabledAndUserHasRequiredPermissions() {
        when(context.authenticatedUser()).thenReturn(appUser);
        when(configurationDomainService.isOrganizationWideAuditViewEnabled()).thenReturn(true);
        when(appUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_AUDIT")).thenReturn(false);
        when(appUser.hasSpecificPermissionTo(OrganizationWideAuditConstants.VIEW_ORGANIZATION_AUDIT_PERMISSION)).thenReturn(true);

        assertThat(service.isOrganizationWideAuditViewEnabledForCurrentUser()).isTrue();
    }
}
