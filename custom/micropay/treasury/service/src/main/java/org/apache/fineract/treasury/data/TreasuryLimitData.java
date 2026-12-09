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
import java.util.List;

/** A limit with its version history. */
public record TreasuryLimitData(Long id, String code, String name, String description, String metric, String metricKey, String gapType,
        String gapBasis, Integer topN, String scopeType, Long scopeId, String currencyCode, String comparison, BigDecimal warningLevel,
        BigDecimal hardLevel, String unit, boolean useOwnLevels, String status, LocalDate effectiveFrom, LocalDate effectiveTo,
        Long notifyRoleId, int version, Long createdBy, OffsetDateTime createdOnUtc, Long lastModifiedBy, OffsetDateTime lastModifiedOnUtc,
        Long activatedBy, LocalDate activatedOnDate, List<History> history) {

    /**
     * @param snapshot
     *            the limit as JSON after the change
     */
    public record History(int version, String action, Long changedBy, OffsetDateTime changedOnUtc, String snapshot) {
    }
}
