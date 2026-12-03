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
package com.micropay.fraud.engine.ruleset;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.fineract.FineractClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/**
 * Reads each tenant's fraud rules from Fineract every fraud.rule-sets.sync-interval-ms (a minute by default), so a
 * version approved there applies here without a restart. When Fineract cannot be reached, or sends rules this engine
 * cannot use, the rules in use stay and the next run tries again.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RuleSetSync {

    private final FraudEngineProperties properties;
    private final FineractClient fineract;
    private final RuleSetProvider provider;

    public boolean isEnabled() {
        return properties.ruleSets().enabled() && fineract.isEnabled();
    }

    @Scheduled(fixedDelayString = "${fraud.rule-sets.sync-interval-ms:60000}", initialDelayString = "${fraud.rule-sets.initial-delay-ms:5000}")
    public void run() {
        if (!isEnabled()) {
            return;
        }
        for (String tenantId : properties.watchlist().tenants()) {
            read(tenantId);
        }
    }

    /** @return whether the read succeeded */
    public boolean read(String tenantId) {
        try {
            final String body = fineract.effectiveRuleSets(tenantId);
            if (body == null || body.isBlank()) {
                throw new IllegalArgumentException("Fineract sent no fraud rules");
            }
            provider.accept(tenantId, body);
            return true;
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("Could not read the fraud rules of tenant {} from Fineract; keeping the rules in use: {}", tenantId, e.getMessage());
            provider.failed(tenantId, e.getMessage());
            return false;
        }
    }
}
