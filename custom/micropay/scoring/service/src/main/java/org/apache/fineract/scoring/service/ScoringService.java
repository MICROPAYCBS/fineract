/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.service;

import java.util.Map;
import java.util.Optional;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringMode;
import org.apache.fineract.scoring.domain.ScoringOutcome;
import org.apache.fineract.scoring.domain.ScoringOverride;
import org.apache.fineract.scoring.domain.ScoringProductConfig;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.engine.ScoringResult;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;

public interface ScoringService {

    /**
     * The product's scoring configuration, when scoring is switched on for it.
     */
    Optional<ScoringProductConfig> findActiveConfig(Long loanProductId);

    /**
     * Scores the loan with its product's active scorecard and saves the decision in a transaction of its own, so the
     * decision is kept even when the caller's transaction rolls back.
     */
    ScoringDecision scoreAndRecord(LoanFacts loan, ScoringProductConfig config, ScoringTrigger trigger);

    /**
     * As {@link #scoreAndRecord}, with an explicit scorecard code and mode, and returning the inputs used as well.
     */
    ScoringRun scoreAndRecord(LoanFacts loan, String scorecardCode, ScoringMode mode, ScoringTrigger trigger);

    /**
     * A recorded decision and the inputs it was made from.
     */
    record ScoringRun(ScoringDecision decision, Map<String, Object> inputs) {
    }

    /**
     * Scores a loan with any scorecard version, drafts included, without saving anything.
     */
    ScoringResult test(Long scorecardId, Long loanId);

    /**
     * The override that applies to the loan: its latest override, unless the loan was scored again on submission or on
     * request after the overridden decision. The re-scoring at approval and disbursal keeps the override, so an
     * override survives the checker's run of the approval.
     */
    Optional<ScoringOverride> findEffectiveOverride(Long loanId);

    /**
     * The outcome that counts for the decision's loan: the effective override's, otherwise the decision's own.
     */
    ScoringOutcome effectiveOutcome(ScoringDecision decision);
}
