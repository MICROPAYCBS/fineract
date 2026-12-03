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
package org.apache.fineract.fraud.riskscore.service;

import com.google.gson.Gson;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.riskscore.data.RiskInputs;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskScoreResult;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.StoredRiskOverride;
import org.apache.fineract.fraud.riskscore.data.StoredRiskScore;
import org.apache.fineract.fraud.riskscore.data.StoredRiskSettings;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calculates a customer's score and keeps what follows from it: the tier in effect (an approved override wins over the
 * computed tier), the next review date, the customer's risk profile (set to the tier in effect) and, when the score or
 * a tier changed, a history row with the factors.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RiskScoreService {

    private static final Gson GSON = new Gson();

    private final RiskScoreRepository repository;
    private final RiskInputCollector collector;
    private final PlatformSecurityContext context;

    public record Outcome(Long clientId, int score, RiskTier computedTier, RiskTier effectiveTier, boolean tierChanged) {
    }

    /** In its own transaction, for callers that must not fail when scoring does (event listeners, the nightly job). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Outcome> recalculateSeparately(Long clientId, String trigger) {
        return recalculate(clientId, trigger);
    }

    /**
     * @return empty when the customer is closed, rejected or withdrawn (they keep their last score)
     */
    @Transactional
    public Optional<Outcome> recalculate(Long clientId, String trigger) {
        if (!repository.clientScorable(clientId)) {
            return Optional.empty();
        }
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final StoredRiskSettings stored = repository.findActiveSettings().orElse(null);
        final RiskScoreSettings settings = stored == null ? RiskScoreSettings.DEFAULTS : stored.settings();
        final RiskInputs inputs = collector.collect(clientId, settings, today);
        final RiskScoreResult result = RiskScoreCalculator.calculate(inputs, settings);
        final StoredRiskOverride override = repository.findOverrideByStatus(clientId, RiskOverrideStatus.ACTIVE)
                .filter(o -> o.inForce(today)).orElse(null);
        final RiskTier effective = override != null ? override.tier() : result.tier();
        final StoredRiskScore current = repository.findScore(clientId).orElse(null);

        final LocalDate firstScored = current != null ? current.firstScoredOn() : today;
        final LocalDate reviewBase = current != null && current.lastReviewedOn() != null ? current.lastReviewedOn() : firstScored;
        final boolean tierChanged = current == null || current.effectiveTier() != effective;
        final String factorsJson = GSON.toJson(result.factors());
        final Integer version = stored == null ? null : stored.versionNo();
        repository.saveScore(new StoredRiskScore(clientId, result.score(), result.tier(), effective, result.hardTrigger(), factorsJson,
                version, trigger, now.atOffset(ZoneOffset.UTC), tierChanged ? now.atOffset(ZoneOffset.UTC) : current.tierChangedOn(),
                firstScored, current == null ? null : current.lastReviewedOn(), current == null ? null : current.lastReviewedBy(),
                current == null ? null : current.reviewNote(), reviewBase.plusMonths(settings.reviewMonths(effective))));

        final boolean changed = current == null || current.score() != result.score() || current.computedTier() != result.tier()
                || tierChanged;
        if (changed) {
            final Map<String, Object> details = new LinkedHashMap<>();
            details.put("computedTier", result.tier().name());
            details.put("effectiveTier", effective.name());
            details.put("hardTrigger", result.hardTrigger());
            details.put("overrideTier", override == null ? null : override.tier().name());
            details.put("overrideId", override == null ? null : override.id());
            details.put("settingsVersion", version);
            details.put("trigger", trigger);
            details.put("factors", result.factors());
            repository.insertHistory(clientId, result.score(), effective, GSON.toJson(details), now, userId());
        }
        syncProfile(clientId, effective);
        return Optional.of(new Outcome(clientId, result.score(), result.tier(), effective, tierChanged));
    }

    /** Records that the customer's risk was reviewed today: the next review moves on by the tier's period. */
    @Transactional
    public LocalDate markReviewed(Long clientId, String note) {
        final StoredRiskScore current = repository.findScore(clientId)
                .orElseThrow(() -> new org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException(
                        "error.msg.client.risk.score.not.calculated", "The customer's risk score has not been calculated yet", clientId));
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final RiskScoreSettings settings = repository.findActiveSettings().map(StoredRiskSettings::settings)
                .orElse(RiskScoreSettings.DEFAULTS);
        final LocalDate next = today.plusMonths(settings.reviewMonths(current.effectiveTier()));
        repository.saveScore(new StoredRiskScore(clientId, current.score(), current.computedTier(), current.effectiveTier(),
                current.hardTrigger(), current.factors(), current.settingsVersion(), current.trigger(), current.calculatedOn(),
                current.tierChangedOn(), current.firstScoredOn(), today, userId(), note, next));
        return next;
    }

    /** Sets the customer's CustomerRiskProfile code value to the tier, when the code has a matching value. */
    void syncProfile(Long clientId, RiskTier tier) {
        final Map<Long, String> values = repository.profileValues();
        final Long target = values.entrySet().stream().filter(e -> tier.profileName().equalsIgnoreCase(e.getValue().trim()))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (target == null) {
            log.warn("The {} code has no value named {}; client {} keeps its risk profile", RiskScoreConstants.CUSTOMER_RISK_PROFILE_CODE,
                    tier.profileName(), clientId);
            return;
        }
        if (!target.equals(repository.currentProfileId(clientId))) {
            repository.updateProfile(clientId, target);
        }
    }

    /** The signed-in user, or the first user when there is none (system work). */
    private Long userId() {
        final AppUser user = context.getAuthenticatedUserIfPresent();
        return user != null ? user.getId() : 1L;
    }
}
