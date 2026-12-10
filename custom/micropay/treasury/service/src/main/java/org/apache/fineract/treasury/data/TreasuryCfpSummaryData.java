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
 * The contingency funding plan on a date: per currency the funding available by source and days to access, the worst
 * stressed gap and survival of each scenario's institution stress run, the coverage of the worst gap by the funding
 * available, and the open activations.
 */
public record TreasuryCfpSummaryData(LocalDate asOfDate, List<Currency> currencies, List<TreasuryCfpActivationData> openActivations) {

    /**
     * @param coverageRatio
     *            the funding available over the worst stressed gap of every scenario; null without a gap
     */
    @Schema(name = "TreasuryCfpSummaryCurrency")
    public record Currency(String currencyCode, BigDecimal totalAvailable, BigDecimal capacityAvailable, List<Source> bySource,
            List<Scenario> scenarios, BigDecimal worstGap, BigDecimal coverageRatio) {
    }

    @Schema(name = "TreasuryCfpSummarySource")

    public record Source(String sourceType, int daysToAccess, BigDecimal amount, int lines) {
    }

    /**
     * @param worstGap
     *            the most negative stressed cumulative gap, as a positive amount; zero when it never turns negative
     */
    public record Scenario(Long runId, String scenarioCode, Integer scenarioVersion, BigDecimal survivalDays, boolean beyondHorizon,
            BigDecimal worstGap, String worstBucket, BigDecimal coverageRatio) {
    }
}
