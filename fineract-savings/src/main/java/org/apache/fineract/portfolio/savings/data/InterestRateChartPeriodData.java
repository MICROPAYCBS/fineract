/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.data;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.fineract.portfolio.interestratechart.data.InterestRateChartData;

/**
 * The dates one interest rate chart of a deposit product is valid for. An account can only be submitted on a date that
 * one of these covers; a null {@code endDate} means the chart is open-ended (valid up to the current business date).
 */
@Getter
@AllArgsConstructor
public final class InterestRateChartPeriodData {

    private final Long id;
    private final String name;
    private final LocalDate fromDate;
    private final LocalDate endDate;

    public static InterestRateChartPeriodData from(final InterestRateChartData chart) {
        return new InterestRateChartPeriodData(chart.getId(), chart.name(), chart.fromDate(), chart.endDate());
    }
}
