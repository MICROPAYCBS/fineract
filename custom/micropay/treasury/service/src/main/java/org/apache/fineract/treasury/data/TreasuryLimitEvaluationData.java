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

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** An evaluation of the limits and what it observed per limit and subject. */
public record TreasuryLimitEvaluationData(Long id, LocalDate asOfDate, String currencyCode, Long officeId, String triggerType,
        Long sourceRunId, Long sourceDealId, int limitsEvaluated, int breachesCreated, int breachesEscalated, int breachesRepeated,
        int breachesCleared, Long createdBy, OffsetDateTime createdOnUtc, List<Line> lines) {

    @Schema(name = "TreasuryLimitEvaluationLine")

    public record Line(int seq, Long limitId, String limitCode, int limitVersion, String metric, String scopeType, Long scopeId,
            String scopeLabel, BigDecimal observedValue, String comparison, BigDecimal warningLevel, BigDecimal hardLevel, String unit,
            String level, String action, Long breachId, String sourceType, Long sourceId, String detail) {
    }
}
