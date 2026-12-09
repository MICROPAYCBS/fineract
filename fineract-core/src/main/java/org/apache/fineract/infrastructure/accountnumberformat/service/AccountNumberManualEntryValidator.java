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

/**
 * Extension point invoked by the account assemblers when a caller supplies an account number by hand. The default
 * {@link NoOpAccountNumberManualEntryValidator} accepts everything; a custom module may supply a stricter
 * implementation (for example to enforce a structured account-number format).
 */
public interface AccountNumberManualEntryValidator {

    void validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType entityAccountType, String accountNumber);
}
