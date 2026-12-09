/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.service;

import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnMissingBean(value = AccountNumberManualEntryValidator.class, ignored = NoOpAccountNumberManualEntryValidator.class)
public class NoOpAccountNumberManualEntryValidator implements AccountNumberManualEntryValidator {

    @Override
    public void validateManualAccountNumberIfStructuredModeEnabled(final EntityAccountType entityAccountType, final String accountNumber) {
        // manual account numbers are accepted as-is unless a custom module supplies a validator
    }
}
