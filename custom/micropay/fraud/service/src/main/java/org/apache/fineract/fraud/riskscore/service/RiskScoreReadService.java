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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.riskscore.data.ClientRiskScoreData;
import org.apache.fineract.fraud.riskscore.data.CountryRiskData;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideData;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskSettingsData;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.RiskTierChange;
import org.apache.fineract.fraud.riskscore.data.StoredRiskScore;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RiskScoreReadService {

    private static final int HISTORY_LIMIT = 50;
    private static final int MAX_PAGE = 500;

    private final RiskScoreRepository repository;

    public ClientRiskScoreData retrieveClient(Long clientId) {
        if (!repository.clientExists(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final List<RiskOverrideData> overrides = repository.listOverrides(clientId);
        final RiskOverrideData active = overrides.stream().filter(o -> RiskOverrideStatus.ACTIVE.name().equals(o.status())).findFirst()
                .orElse(null);
        final RiskOverrideData pending = overrides.stream().filter(o -> RiskOverrideStatus.PENDING.name().equals(o.status())).findFirst()
                .orElse(null);
        final StoredRiskScore s = repository.findScore(clientId).orElse(null);
        if (s == null) {
            return new ClientRiskScoreData(clientId, false, null, null, null, false, List.of(), null, null, null, null, null, null, null,
                    null, false, active, pending, overrides, List.of());
        }
        return new ClientRiskScoreData(clientId, true, s.score(), s.computedTier().name(), s.effectiveTier().name(), s.hardTrigger(),
                repository.parseFactors(s.factors()), s.settingsVersion(), s.trigger(),
                s.calculatedOn() == null ? null : s.calculatedOn().toInstant().toString(), iso(s.firstScoredOn()), iso(s.lastReviewedOn()),
                repository.usernameOf(s.lastReviewedBy()), s.reviewNote(), iso(s.nextReviewDate()),
                s.nextReviewDate() != null && !s.nextReviewDate().isAfter(today), active, pending, overrides,
                repository.history(clientId, HISTORY_LIMIT));
    }

    public Map<String, Object> list(List<RiskTier> tiers, Boolean reviewDue, Boolean overridden, Long officeId, String search,
            String orderBy, Integer offset, Integer limit) {
        final int pageSize = limit == null || limit <= 0 ? 50 : Math.min(limit, MAX_PAGE);
        final int start = offset == null || offset < 0 ? 0 : offset;
        final RiskScoreRepository.ListPage page = repository.list(
                new RiskScoreRepository.ListFilter(tiers, reviewDue, overridden, officeId, search, DateUtils.getBusinessLocalDate()),
                orderBy, start, pageSize);
        return Map.of("totalFilteredRecords", page.total(), "pageItems", page.items(), "tierCounts", repository.tierCounts());
    }

    public List<RiskSettingsData> settings() {
        return repository.listSettings();
    }

    public List<CountryRiskData> countries() {
        return repository.listCountries();
    }

    public List<RiskTierChange> tierChanges(LocalDateTime since, Long afterClientId, Integer limit) {
        final int pageSize = limit == null || limit <= 0 ? 500 : Math.min(limit, 5000);
        return repository.tierChanges(since, afterClientId, pageSize);
    }

    private static String iso(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
