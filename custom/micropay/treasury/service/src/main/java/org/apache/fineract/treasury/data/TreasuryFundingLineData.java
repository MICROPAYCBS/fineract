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
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * A contingency funding line. {@code availableAmount} is what can be drawn: the amount entered, or the committed amount
 * less what is drawn.
 */
public record TreasuryFundingLineData(Long id, String code, String name, String sourceType, Long counterpartyId, String currencyCode,
        BigDecimal committedAmount, BigDecimal drawnAmount, BigDecimal availableAmount, BigDecimal enteredAvailableAmount, int daysToAccess,
        LocalDate expiryDate, Long ownerUserId, String ownerName, String status, boolean includeInCapacity, String description,
        Long createdBy, OffsetDateTime createdOnUtc, Long lastModifiedBy, OffsetDateTime lastModifiedOnUtc) {
}
