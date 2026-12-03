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
package com.micropay.fraud.engine.risktier;

import com.micropay.fraud.engine.alert.AlertRepository;
import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.fineract.FineractClient;
import com.micropay.fraud.engine.fineract.FineractClient.RiskTierChange;
import com.micropay.fraud.engine.notify.AlertRaised;
import com.micropay.fraud.engine.store.ClientProfileRepository;
import com.micropay.fraud.engine.store.ClientProfileRepository.ClientKey;
import com.micropay.fraud.engine.store.SyncStateRepository;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/**
 * Keeps customer risk tiers in step with Fineract's risk scoring. When a customer's alerts change (raised, reviewed,
 * closed) they are marked; each run reports the marked customers' alert counts to Fineract, which rescores them and
 * answers with the tier, then reads the tier changes Fineract made for any other reason. Nothing is sent from the event
 * thread, so a slow or absent Fineract never holds up transaction scoring; marked customers wait for the next run.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RiskTierSync {

    static final String CURSOR = "risk-tier-cursor";
    private static final int PAGE = 500;
    private static final String EPOCH = "1970-01-01T00:00:00Z";

    private final FraudEngineProperties properties;
    private final FineractClient fineract;
    private final ClientProfileRepository clients;
    private final AlertRepository alerts;
    private final SyncStateRepository syncState;
    private final Clock clock;

    public boolean isEnabled() {
        return properties.riskTiers().enabled() && fineract.isEnabled();
    }

    /** A customer's alerts changed: their counts go to Fineract at the next run. */
    public void alertsChanged(String tenantId, Long clientId) {
        if (isEnabled() && tenantId != null && clientId != null) {
            clients.markRiskSignalsChanged(tenantId, clientId, clock.instant());
        }
    }

    @EventListener
    public void onAlertRaised(AlertRaised alert) {
        alertsChanged(alert.tenantId(), alert.clientId());
    }

    @Scheduled(fixedDelayString = "${fraud.risk-tiers.sync-interval-ms:60000}", initialDelayString = "${fraud.risk-tiers.sync-interval-ms:60000}")
    public void run() {
        if (!isEnabled()) {
            return;
        }
        try {
            reportSignals();
            for (String tenantId : properties.watchlist().tenants()) {
                readTierChanges(tenantId);
            }
        } catch (RestClientException e) {
            log.warn("Could not exchange customer risk tiers with Fineract; trying again at the next run: {}", e.getMessage());
        }
    }

    /** @return how many customers' counts were reported */
    int reportSignals() {
        int reported = 0;
        List<ClientKey> changed;
        do {
            changed = clients.findRiskSignalsChanged(PAGE);
            for (ClientKey key : changed) {
                final int[] counts = alerts.riskSignals(key.tenantId(), key.clientId());
                try {
                    fineract.reportRiskSignals(key.tenantId(), key.clientId(), counts[0], counts[1], counts[2])
                            .ifPresent(tier -> clients.saveRiskTier(key.tenantId(), key.clientId(), tier, clock.instant()));
                } catch (org.springframework.web.client.HttpClientErrorException e) {
                    // refused for this customer (unknown to Fineract, say): do not retry it forever
                    log.warn("Fineract refused the alert counts of client {} in tenant {}: {}", key.clientId(), key.tenantId(),
                            e.getMessage());
                }
                clients.clearRiskSignalsChanged(key.tenantId(), key.clientId());
                reported++;
            }
        } while (changed.size() == PAGE);
        return reported;
    }

    /** @return how many tier changes were read */
    int readTierChanges(String tenantId) {
        int read = 0;
        String since = EPOCH;
        long afterClient = 0;
        final String cursor = syncState.find(tenantId, CURSOR).orElse(null);
        if (cursor != null && cursor.contains("|")) {
            since = cursor.substring(0, cursor.indexOf('|'));
            afterClient = Long.parseLong(cursor.substring(cursor.indexOf('|') + 1));
        }
        List<RiskTierChange> page;
        do {
            page = fineract.riskTierChanges(tenantId, since, afterClient, PAGE);
            for (RiskTierChange change : page) {
                clients.saveRiskTier(tenantId, change.clientId(), change.tier(), clock.instant());
                since = change.changedOn();
                afterClient = change.clientId();
                read++;
            }
            if (!page.isEmpty()) {
                syncState.save(tenantId, CURSOR, since + "|" + afterClient, clock.instant());
            }
        } while (page.size() == PAGE);
        return read;
    }
}
