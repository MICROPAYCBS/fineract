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

/**
 * Extension point for posting a transaction at a servicing office other than the account home office. The default
 * {@link NoOpCrossBranchTransactionAccessService} never enables cross-branch posting; a custom module may supply the
 * real matrix check.
 */
public interface CrossBranchTransactionAccessService {

    boolean isCrossBranchTransactionEnabledForCurrentUser();

    /**
     * Returns the servicing office when the current user is transacting away from the account home office via the
     * cross-branch matrix. Empty when the transaction is at the home office or within the user's office hierarchy.
     */
    Optional<Office> resolveTransactionOffice(Office homeOffice);
}
