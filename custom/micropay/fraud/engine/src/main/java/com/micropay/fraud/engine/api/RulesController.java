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

import com.micropay.fraud.engine.ruleset.RuleSetProvider;
import com.micropay.fraud.engine.ruleset.RuleSetStatus;
import com.micropay.fraud.engine.ruleset.RuleSetSync;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Which version of the fraud rules the engine scores each tenant with, and how its reads from Fineract went. Requires
 * the X-API-Key header.
 */
@RestController
@RequestMapping("/api/v1/rules")
@RequiredArgsConstructor
public class RulesController {

    private final RuleSetProvider provider;
    private final RuleSetSync sync;

    /** One tenant when tenantId is given; otherwise every tenant the engine reads rules for or has scored. */
    @GetMapping("/status")
    public List<RuleSetStatus> status(@RequestParam(required = false) String tenantId) {
        return tenantId == null || tenantId.isBlank() ? provider.status() : List.of(provider.status(tenantId));
    }

    /** Reads the tenant's rules from Fineract now instead of at the next run (after an approval, say). */
    @PostMapping("/refresh")
    public RuleSetStatus refresh(@RequestParam(defaultValue = "default") String tenantId) {
        if (sync.isEnabled()) {
            sync.read(tenantId);
        }
        return provider.status(tenantId);
    }
}
