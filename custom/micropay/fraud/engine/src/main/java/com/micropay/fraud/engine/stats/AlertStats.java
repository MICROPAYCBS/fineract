/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.stats;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Figures for the dashboard overview and reports.
 *
 * @param open
 *            the current backlog (alerts not closed), whatever the period
 * @param byType
 *            alerts raised in the period, by type; likewise {@code bySeverity}, {@code byStatus} and {@code byVerdict}
 *            ({@code NONE} for alerts without a verdict)
 * @param daily
 *            alerts raised per day (UTC) in the period
 * @param reasons
 *            per reason code, how many alerts in the period carried it and how analysts judged them, which shows how
 *            precise each rule is
 */
public record AlertStats(Instant from, Instant to, long total, long transactionsScored, Backlog open, Map<String, Long> byType,
        Map<String, Long> bySeverity, Map<String, Long> byStatus, Map<String, Long> byVerdict, List<Day> daily, List<ReasonStats> reasons) {

    public record Backlog(long total, long high, long medium, long low, long unassigned) {
    }

    public record Day(LocalDate date, long transaction, long watchlist) {
    }

    public record ReasonStats(String code, long alerts, long fraud, long notFraud) {
    }
}
