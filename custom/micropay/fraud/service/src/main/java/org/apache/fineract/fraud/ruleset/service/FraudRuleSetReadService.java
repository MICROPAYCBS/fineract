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
package org.apache.fineract.fraud.ruleset.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.ruleset.data.EffectiveFraudRuleSets;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSetData;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.data.StoredFraudRuleSet;
import org.apache.fineract.fraud.ruleset.exception.FraudRuleSetNotFoundException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.springframework.stereotype.Service;

/**
 * The fraud rule set versions as users and the fraud engine see them. An approved version is SCHEDULED until its
 * effective time, ACTIVE while it is the latest one in effect and RETIRED after a later one takes over.
 */
@Service
@RequiredArgsConstructor
public class FraudRuleSetReadService {

    private final FraudRuleSetRepository repository;

    public List<FraudRuleSetData> list() {
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final Long inForce = repository.findInForce(now).map(StoredFraudRuleSet::id).orElse(null);
        return repository.list().stream().map(v -> withShownStatus(v, inForce, now)).toList();
    }

    public FraudRuleSetData get(Long id) {
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final Long inForce = repository.findInForce(now).map(StoredFraudRuleSet::id).orElse(null);
        return repository.findData(id).map(v -> withShownStatus(v, inForce, now)).orElseThrow(() -> new FraudRuleSetNotFoundException(id));
    }

    /** The version in force now and the next scheduled one, for the fraud engine. */
    public EffectiveFraudRuleSets effective() {
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final FraudRuleSetData current = repository.findInForce(now).flatMap(v -> repository.findData(v.id()))
                .map(v -> v.withStatus(FraudRuleSetConstants.ACTIVE)).orElse(null);
        final FraudRuleSetData next = repository.findNextScheduled(now).flatMap(v -> repository.findData(v.id()))
                .map(v -> v.withStatus(FraudRuleSetConstants.SCHEDULED)).orElse(null);
        return new EffectiveFraudRuleSets(current, next, FraudRuleSetRepository.isoUtc(now));
    }

    /** The settings in force now; the starting values when no version is approved (never after the first migration). */
    public FraudRuleSettings inForce() {
        return inForceVersion().map(StoredFraudRuleSet::settings).orElse(FraudRuleSettings.DEFAULTS);
    }

    public Optional<StoredFraudRuleSet> inForceVersion() {
        return repository.findInForce(DateUtils.getAuditLocalDateTime());
    }

    static FraudRuleSetData withShownStatus(FraudRuleSetData version, Long inForceId, LocalDateTime now) {
        if (!FraudRuleSetConstants.APPROVED.equals(version.status())) {
            return version;
        }
        if (Objects.equals(version.id(), inForceId)) {
            return version.withStatus(FraudRuleSetConstants.ACTIVE);
        }
        final LocalDateTime effective = version.effectiveFrom() == null ? null
                : LocalDateTime.parse(version.effectiveFrom().substring(0, version.effectiveFrom().length() - 1));
        return version
                .withStatus(effective != null && effective.isAfter(now) ? FraudRuleSetConstants.SCHEDULED : FraudRuleSetConstants.RETIRED);
    }
}
