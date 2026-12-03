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
package org.apache.fineract.fraud.blacklist.service;

import java.time.LocalDate;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The nightly upkeep of blacklist entries, each entry in its own transaction so one failure does not stop the rest:
 * <ol>
 * <li>entries past their end date are removed and their account blocks lifted;</li>
 * <li>active entries whose review date has arrived become PENDING_REVIEW (they keep blocking);</li>
 * <li>entries no longer in force give up their account blocks;</li>
 * <li>entries in force that block money get their account blocks placed, which covers entries whose start date has
 * arrived and accounts opened or activated since.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlacklistMaintenanceService {

    private final BlacklistRepository repository;
    private final BlacklistEffectService effectService;
    private final PlatformSecurityContext context;
    private final PlatformTransactionManager transactionManager;

    public record RunSummary(int expired, int flaggedForReview, int synced, int failed) {
    }

    public RunSummary run() {
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final Long userId = context.authenticatedUser().getId();
        final TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        final int[] failed = { 0 };

        final int expired = forEach(tx, repository.findExpiredOpenEntryIds(today), failed, entryId -> {
            repository.updateStatus(entryId, BlacklistStatus.REMOVED, userId, DateUtils.getAuditOffsetDateTime());
            effectService.liftAll(entryId, today);
        });
        final int flagged = forEach(tx, repository.findActiveEntryIdsDueForReview(today), failed,
                entryId -> repository.updateStatus(entryId, BlacklistStatus.PENDING_REVIEW, userId, DateUtils.getAuditOffsetDateTime()));
        int synced = forEach(tx, repository.findNotInForceEntryIdsWithEffects(today), failed,
                entryId -> effectService.liftAll(entryId, today));
        synced += forEach(tx, repository.findInForceMoneyBlockingEntryIds(today), failed,
                entryId -> repository.findById(entryId, today).ifPresent(entry -> effectService.sync(entry, today)));

        final RunSummary summary = new RunSummary(expired, flagged, synced, failed[0]);
        log.info("Blacklist upkeep on {}: {}", today, summary);
        return summary;
    }

    /**
     * Places the money blocks of the client's entries in force, for example when one of their accounts is activated.
     */
    public void syncClient(Long clientId) {
        final LocalDate today = DateUtils.getBusinessLocalDate();
        for (Long entryId : repository.findInForceMoneyBlockingEntryIdsOfClient(clientId, today)) {
            repository.findById(entryId, today).ifPresent((BlacklistEntryData entry) -> effectService.sync(entry, today));
        }
    }

    private static int forEach(TransactionTemplate tx, Iterable<Long> entryIds, int[] failed, Consumer<Long> action) {
        int done = 0;
        for (Long entryId : entryIds) {
            try {
                tx.executeWithoutResult(status -> action.accept(entryId));
                done++;
            } catch (RuntimeException e) {
                failed[0]++;
                log.error("Blacklist upkeep failed for entry {}", entryId, e);
            }
        }
        return done;
    }
}
