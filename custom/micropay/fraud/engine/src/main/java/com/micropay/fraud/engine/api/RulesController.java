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
