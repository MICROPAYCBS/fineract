/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
