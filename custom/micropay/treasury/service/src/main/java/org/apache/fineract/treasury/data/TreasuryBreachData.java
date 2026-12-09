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

/** A breach of a limit, with the levels it was compared with, its occurrences, handling and comment thread. */
public record TreasuryBreachData(Long id, Long limitId, String limitCode, int limitVersion, String metric, String metricKey,
        String scopeType, Long scopeId, String scopeLabel, String currencyCode, LocalDate asOfDate, BigDecimal observedValue, String level,
        String lastLevel, String comparison, BigDecimal warningLevel, BigDecimal hardLevel, String unit, String sourceType, Long sourceId,
        Long evaluationId, String detail, String status, LocalDate firstSeenOn, LocalDate lastSeenOn, int occurrences,
        LocalDate escalatedOn, LocalDate clearedOn, Long acknowledgedBy, OffsetDateTime acknowledgedOnUtc, Long resolvedBy,
        LocalDate resolvedOnDate, OffsetDateTime resolvedOnUtc, String resolutionComment, OffsetDateTime createdOnUtc,
        List<Comment> comments) {

    public record Comment(Long id, String kind, String comment, Long createdBy, OffsetDateTime createdOnUtc) {
    }
}
