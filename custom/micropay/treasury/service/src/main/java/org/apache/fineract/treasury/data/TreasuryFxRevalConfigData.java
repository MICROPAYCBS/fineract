/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import java.util.List;

/** How a foreign currency GL account is revalued, with the treasury accounts that post to it. */
public record TreasuryFxRevalConfigData(Long id, Long glAccountId, String currencyCode, Long adjustmentGlAccountId, Long gainGlAccountId,
        Long lossGlAccountId, boolean active, String note, List<String> treasuryAccounts) {
}
