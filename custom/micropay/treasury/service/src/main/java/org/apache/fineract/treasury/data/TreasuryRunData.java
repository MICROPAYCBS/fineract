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

/**
 * A stored run: LADDER runs with their bucket totals (every line from {@code GET /runs/{id}/lines}), RATIOS runs with
 * their ratios and components.
 *
 * @param opening
 *            LADDER: the opening stock of liquid treasury accounts, part of the first bucket
 * @param sourceRunId
 *            RATIOS: the ladder run; RETURN: the ratios run
 */
public record TreasuryRunData(Long id, String runType, LocalDate asOfDate, String currencyCode, Long officeId, Long ruleSetId,
        int ruleSetVersion, Long assumptionSetId, Integer assumptionSetVersion, String status, String notes, BigDecimal opening,
        BigDecimal beyondHorizon, Long sourceRunId, Long submittedBy, LocalDate submittedOnDate, Long createdBy,
        OffsetDateTime createdOnUtc, List<Line> buckets, List<Ratio> ratios) {

    /** A line: a source line in a bucket, or (source TOTAL) the bucket's totals with its net and cumulative gap. */
    @Schema(name = "TreasuryRunLine")
    public record Line(int bucketSeq, String bucketCode, String source, String lineCode, Long productId, String productName,
            BigDecimal inflow, BigDecimal outflow, BigDecimal contractual, BigDecimal behavioural, BigDecimal net, BigDecimal cumulativeGap,
            String rateType) {
    }

    @Schema(name = "TreasuryRunRatio")

    public record Ratio(int seq, String code, String name, String direction, BigDecimal numerator, BigDecimal denominator,
            BigDecimal result, BigDecimal limit, BigDecimal warning, String status, boolean inReturn, List<Component> components) {
    }

    @Schema(name = "TreasuryRunComponent")

    public record Component(String part, int seq, String type, String label, String reference, BigDecimal sourceAmount,
            BigDecimal excludedPledged, BigDecimal excludedMaturity, BigDecimal haircut, BigDecimal weight, int sign,
            BigDecimal eligibleAmount) {
    }
}
