/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
