/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.limit;

import static org.apache.fineract.scoring.api.ScoringApiConstants.MODULE_ENABLED_PROPERTY;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.scoring.domain.ScoringClientLimit;
import org.apache.fineract.scoring.domain.ScoringClientLimitRepository;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringLimitPolicy;
import org.apache.fineract.scoring.domain.ScoringLimitPolicyRepository;
import org.apache.fineract.scoring.domain.ScoringLimitStatus;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.apache.fineract.scoring.service.ScoringService;
import org.apache.fineract.scoring.service.ScoringService.ScoringRun;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scores one client under one policy and replaces the client's limit, in a transaction of its own so one client's
 * failure does not stop the run.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ClientLimitWriter {

    private final ScoringLimitPolicyRepository policyRepository;
    private final ScoringClientLimitRepository limitRepository;
    private final ScoringService scoringService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ScoringClientLimit scoreClient(final Long policyId, final Long clientId, final LocalDate today) {
        final ScoringLimitPolicy policy = this.policyRepository.findById(policyId).orElseThrow();
        final ScoringRun run = this.scoringService.scoreAndRecord(LoanFacts.forClient(clientId, policy.getLoanProductId()),
                policy.getScorecardCode(), policy.getMode(), ScoringTrigger.NIGHTLY);
        final ScoringDecision decision = run.decision();
        final BigDecimal amount = LimitCalculator.calculate(policy, decision.getGrade(), decision.getOutcome(), run.inputs());

        this.limitRepository.findFirstByClientIdAndPolicyIdAndStatusOrderByIdDesc(clientId, policyId, ScoringLimitStatus.ACTIVE)
                .ifPresent(previous -> {
                    previous.setStatus(ScoringLimitStatus.SUPERSEDED);
                    this.limitRepository.save(previous);
                });
        final ScoringClientLimit limit = new ScoringClientLimit();
        limit.setClientId(clientId);
        limit.setPolicyId(policyId);
        limit.setLoanProductId(policy.getLoanProductId());
        limit.setAmount(amount);
        limit.setGrade(decision.getGrade());
        limit.setDecisionId(decision.getId());
        limit.setValidFrom(today);
        limit.setValidTo(today.plusDays(policy.getValidDays() - 1L));
        limit.setStatus(ScoringLimitStatus.ACTIVE);
        return this.limitRepository.saveAndFlush(limit);
    }
}
