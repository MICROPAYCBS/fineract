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
import java.time.OffsetDateTime;

public record TreasuryAccountData(Long id, String code, String name, String accountType, Long glAccountId, String glAccountCode,
        String glAccountName, Long officeId, String officeName, String currencyCode, String counterpartyName, String externalAccountNumber,
        BigDecimal minBalance, BigDecimal maxBalance, String status, OffsetDateTime createdOnUtc, OffsetDateTime lastModifiedOnUtc) {
}
