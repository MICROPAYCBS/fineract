/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.service;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.StoredRiskOverride;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The nightly run: ends overrides past their expiry date, then recalculates every open customer, each in its own
 * transaction so one failure does not stop the rest. This is also when deposits, settings and country list changes
 * reach the scores of customers nothing else touched.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RiskScoreMaintenanceService {

    private static final int PAGE = 500;

    private final RiskScoreRepository repository;
    private final RiskScoreService scoreService;
    private final PlatformSecurityContext context;
    private final PlatformTransactionManager transactionManager;

    public record RunSummary(int expiredOverrides, int scored, int tierChanges, int failed) {
    }

    public RunSummary run() {
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final Long userId = context.authenticatedUser().getId();
        final TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        int failed = 0;

        int expired = 0;
        for (StoredRiskOverride override : repository.findExpiredOverrides(today)) {
            try {
                tx.executeWithoutResult(status -> repository.endOverride(override.id(), RiskOverrideStatus.EXPIRED, userId,
                        DateUtils.getAuditLocalDateTime()));
                expired++;
            } catch (RuntimeException e) {
                failed++;
                log.error("Could not end expired risk override {}", override.id(), e);
            }
        }

        int scored = 0;
        int changes = 0;
        Long after = 0L;
        List<Long> clientIds;
        do {
            clientIds = repository.clientIdsToScore(after, PAGE);
            for (Long clientId : clientIds) {
                try {
                    final var outcome = tx.execute(status -> scoreService.recalculate(clientId, RiskScoreConstants.TRIGGER_NIGHTLY));
                    if (outcome != null && outcome.isPresent()) {
                        scored++;
                        if (outcome.get().tierChanged()) {
                            changes++;
                        }
                    }
                } catch (RuntimeException e) {
                    failed++;
                    log.error("Could not recalculate the risk score of client {}", clientId, e);
                }
                after = clientId;
            }
        } while (clientIds.size() == PAGE);

        final RunSummary summary = new RunSummary(expired, scored, changes, failed);
        log.info("Client risk scoring on {}: {}", today, summary);
        return summary;
    }
}
