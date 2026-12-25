/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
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
        } catch (RestClientException e) {
            log.warn("Could not report customers' alert counts to Fineract; trying again at the next run: {}", e.getMessage());
        }
        for (String tenantId : properties.watchlist().tenants()) {
            try {
                readTierChanges(tenantId);
            } catch (RestClientException e) {
                log.warn("Could not read the risk tier changes of tenant {} from Fineract; trying again at the next run: {}", tenantId,
                        e.getMessage());
            }
        }
    }

    /** @return how many customers are done with, their counts reported or refused for good */
    int reportSignals() {
        int done = 0;
        ClientKey last = new ClientKey("", Long.MIN_VALUE);
        List<ClientKey> changed;
        do {
            changed = clients.findRiskSignalsChanged(last, PAGE);
            for (ClientKey key : changed) {
                if (report(key)) {
                    done++;
                }
                last = key;
            }
        } while (changed.size() == PAGE);
        return done;
    }

    /**
     * @return false when Fineract failed on this customer, who stays marked for the next run
     * @throws RestClientException
     *             when Fineract cannot be reached or does not accept the engine's user: no other customer would do
     *             better
     */
    private boolean report(ClientKey key) {
        final int[] counts = alerts.riskSignals(key.tenantId(), key.clientId());
        try {
            fineract.reportRiskSignals(key.tenantId(), key.clientId(), counts[0], counts[1], counts[2])
                    .ifPresent(tier -> clients.saveRiskTier(key.tenantId(), key.clientId(), tier, clock.instant()));
        } catch (HttpClientErrorException.BadRequest | HttpClientErrorException.NotFound e) {
            // refused for this customer (unknown to Fineract, say): do not retry it forever
            log.warn("Fineract refused the alert counts of client {} in tenant {}: {}", key.clientId(), key.tenantId(), e.getMessage());
        } catch (HttpServerErrorException.InternalServerError e) {
            // may concern this customer alone, so it must not hold up the others
            log.warn("Fineract failed on the alert counts of client {} in tenant {}; trying again at the next run: {}", key.clientId(),
                    key.tenantId(), e.getMessage());
            return false;
        }
        clients.clearRiskSignalsChanged(key.tenantId(), key.clientId());
        if (!Arrays.equals(counts, alerts.riskSignals(key.tenantId(), key.clientId()))) {
            // an alert changed while Fineract was answering
            clients.markRiskSignalsChanged(key.tenantId(), key.clientId(), clock.instant());
        }
        return true;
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
