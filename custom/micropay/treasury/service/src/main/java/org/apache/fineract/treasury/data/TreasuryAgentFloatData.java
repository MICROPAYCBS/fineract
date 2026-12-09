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

import java.math.BigDecimal;

/**
 * An agent float with the live balance of its savings account and the level status against its minimum and maximum.
 * {@code pendingTopUps} and {@code pendingSweeps} are approved requests not yet executed.
 */
public record TreasuryAgentFloatData(Long id, Long clientId, String clientName, Long officeId, String officeName, Long savingsAccountId,
        String savingsAccountNo, String currencyCode, Long treasuryAccountId, String treasuryAccountCode, BigDecimal balance,
        BigDecimal minFloat, BigDecimal maxFloat, String levelStatus, BigDecimal pendingTopUps, BigDecimal pendingSweeps, String status) {
}
