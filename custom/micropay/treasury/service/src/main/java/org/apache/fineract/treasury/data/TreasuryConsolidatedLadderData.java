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
 * Each currency's latest ladder run of the date, its bucket totals converted to base at MID, and their sum per bucket.
 */
public record TreasuryConsolidatedLadderData(LocalDate asOfDate, String baseCurrency, Long officeId, List<CurrencyRun> currencies,
        List<Bucket> buckets) {

    public record CurrencyRun(String currencyCode, Long runId, BigDecimal midRate, LocalDate rateDate, String note) {
    }

    @Schema(name = "TreasuryConsolidatedLadderBucket")

    public record Bucket(int seq, String code, BigDecimal inflowBase, BigDecimal outflowBase, BigDecimal netBase,
            BigDecimal cumulativeBase) {
    }
}
