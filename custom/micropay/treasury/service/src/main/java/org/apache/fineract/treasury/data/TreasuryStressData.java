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
import java.util.List;

/**
 * A STRESS run: the scenario, the survival horizon, the buckets, the capacity and the lines before and after the
 * shocks.
 */
public record TreasuryStressData(Long runId, LocalDate asOfDate, String currencyCode, Long officeId, Long ladderRunId, Long scenarioId,
        String scenarioCode, Integer scenarioVersion, BigDecimal survivalDays, boolean beyondHorizon, BigDecimal baselineSurvivalDays,
        List<Bucket> buckets, List<Capacity> capacity, List<Line> lines) {

    @Schema(name = "TreasuryStressBucket")

    public record Bucket(int seq, String code, int fromDay, Integer toDay, BigDecimal baselineNet, BigDecimal baselineCumulative,
            BigDecimal stressedNet, BigDecimal stressedCumulative, BigDecimal liquidCapacity, BigDecimal fundingCapacity,
            BigDecimal baselineCapacity, BigDecimal position) {
    }

    public record Capacity(String kind, String reference, String label, BigDecimal sourceAmount, BigDecimal excludedAmount,
            BigDecimal haircut, BigDecimal shockHaircut, BigDecimal eligibleAmount, Integer daysToAccess, boolean frozen, String note) {
    }

    @Schema(name = "TreasuryStressLine")

    public record Line(int bucketSeq, String bucketCode, String source, String lineCode, Long productId, String productName,
            BigDecimal baselineAmount, BigDecimal stressedAmount, String shocks) {
    }
}
