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

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.audit.api.OrganizationWideAuditConstants;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Primary
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrganizationWideAuditAccessReadServiceImpl implements OrganizationWideAuditAccessReadService {

    private final MicropayConfigurationService configurationDomainService;
    private final PlatformSecurityContext context;

    @Override
    public boolean isOrganizationWideAuditViewEnabledForCurrentUser() {
        if (!this.configurationDomainService.isOrganizationWideAuditViewEnabled()) {
            return false;
        }
        final AppUser user = this.context.authenticatedUser();
        if (user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_AUDIT")) {
            return false;
        }
        return user.hasSpecificPermissionTo(OrganizationWideAuditConstants.VIEW_ORGANIZATION_AUDIT_PERMISSION);
    }
}
