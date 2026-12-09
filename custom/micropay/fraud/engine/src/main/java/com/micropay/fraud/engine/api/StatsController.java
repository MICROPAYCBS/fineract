/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.api;

import com.micropay.fraud.engine.stats.AlertStats;
import com.micropay.fraud.engine.stats.StatsRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Alert figures for the dashboard. The period defaults to the last 30 days. Requires the X-API-Key header.
 */
@RestController
@RequestMapping("/api/v1/stats")
@RequiredArgsConstructor
public class StatsController {

    static final Duration DEFAULT_PERIOD = Duration.ofDays(30);

    private final StatsRepository stats;
    private final Clock clock;

    @GetMapping
    public AlertStats stats(@RequestParam(required = false) String tenantId, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        final Instant end = to != null ? to : clock.instant();
        final Instant start = from != null ? from : end.minus(DEFAULT_PERIOD);
        return stats.stats(tenantId, start, end);
    }
}
