/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.infrastructure.interbranch;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.interbranch.api.CrossBranchServicingConstants;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MicropayCrossBranchClientAccessReadService implements CrossBranchClientAccessReadService {

    private final MicropayConfigurationService micropayConfigurationService;
    private final PlatformSecurityContext context;

    @Override
    public boolean isCrossBranchClientAccessEnabledForCurrentUser() {
        if (!this.micropayConfigurationService.isCrossBranchServicingEnabled()) {
            return false;
        }
        final AppUser user = this.context.authenticatedUser();
        return user.hasSpecificPermissionTo(CrossBranchServicingConstants.VIEW_OTHER_BRANCH_CLIENT_PERMISSION);
    }
}
