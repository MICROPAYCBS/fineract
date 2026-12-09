/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnMissingBean(value = CrossBranchClientAccessReadService.class, ignored = DisabledCrossBranchClientAccessReadService.class)
public class DisabledCrossBranchClientAccessReadService implements CrossBranchClientAccessReadService {

    @Override
    public boolean isCrossBranchClientAccessEnabledForCurrentUser() {
        return false;
    }
}
