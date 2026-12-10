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
 * A REPRICING run: the GL totals, the non-sensitive positions, per bucket RSA and RSL by rate type with the gaps, the
 * change in net interest income per rate shock, and the positions by bucket, source, side and rate type.
 */
public record TreasuryRepricingData(Long runId, LocalDate asOfDate, String currencyCode, Long officeId, Long ruleSetId,
        Integer ruleSetVersion, Long ladderRunId, BigDecimal totalAssets, BigDecimal totalLiabilities, BigDecimal rsa, BigDecimal rsl,
        BigDecimal nonSensitiveAssets, BigDecimal nonSensitiveLiabilities, BigDecimal cumulativeGapYear,
        BigDecimal cumulativeGapYearPercent, BigDecimal coreCapital, List<Bucket> buckets, List<Shock> shocks, List<Breakdown> breakdown) {

    @Schema(name = "TreasuryRepricingBucket")

    public record Bucket(int seq, String code, int fromDay, Integer toDay, BigDecimal rsaFixed, BigDecimal rsaFloating,
            BigDecimal rsaAdministered, BigDecimal rslFixed, BigDecimal rslFloating, BigDecimal rslAdministered, BigDecimal rsa,
            BigDecimal rsl, BigDecimal gap, BigDecimal cumulativeGap, BigDecimal gapPercent, BigDecimal cumulativePercent,
            BigDecimal rsaRslRatio) {
    }

    /**
     * @param earPercent
     *            the loss as a percentage of core capital; null for a gain or without core capital
     */
    @Schema(name = "TreasuryRepricingShock")
    public record Shock(int shockBp, BigDecimal deltaNii, BigDecimal earPercent) {
    }

    /**
     * @param bucketCode
     *            null for non-sensitive positions
     */
    @Schema(name = "TreasuryRepricingBreakdown")
    public record Breakdown(String bucketCode, String source, String side, String rateType, BigDecimal amount) {
    }
}
