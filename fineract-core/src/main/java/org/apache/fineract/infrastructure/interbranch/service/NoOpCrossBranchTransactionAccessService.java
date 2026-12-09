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

import java.util.Optional;
import org.apache.fineract.organisation.office.domain.Office;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

/**
 * Default when no cross-branch servicing module is present: every transaction is posted at the account home office.
 */
@Service
@ConditionalOnMissingBean(value = CrossBranchTransactionAccessService.class, ignored = NoOpCrossBranchTransactionAccessService.class)
public class NoOpCrossBranchTransactionAccessService implements CrossBranchTransactionAccessService {

    @Override
    public boolean isCrossBranchTransactionEnabledForCurrentUser() {
        return false;
    }

    @Override
    public Optional<Office> resolveTransactionOffice(final Office homeOffice) {
        return Optional.empty();
    }
}
