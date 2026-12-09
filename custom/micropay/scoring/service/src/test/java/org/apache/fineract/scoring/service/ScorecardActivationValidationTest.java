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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.apache.fineract.scoring.domain.Scorecard;
import org.apache.fineract.scoring.domain.ScorecardGradeBand;
import org.apache.fineract.scoring.domain.ScorecardType;
import org.apache.fineract.scoring.domain.ScoringOutcome;
import org.apache.fineract.scoring.exception.ScoringConfigurationException;
import org.junit.jupiter.api.Test;

class ScorecardActivationValidationTest {

    @Test
    void scorecardWithoutBandsCannotBeActivated() {
        assertThrows(ScoringConfigurationException.class, () -> ScorecardWritePlatformServiceImpl.validateForActivation(scorecard()));
    }

    @Test
    void overlappingBandsCannotBeActivated() {
        final Scorecard scorecard = scorecard();
        scorecard.addGradeBand(band("A", 500, 1000));
        scorecard.addGradeBand(band("B", 400, 500));

        assertThrows(ScoringConfigurationException.class, () -> ScorecardWritePlatformServiceImpl.validateForActivation(scorecard));
    }

    @Test
    void adjacentBandsCanBeActivatedInAnyOrder() {
        final Scorecard scorecard = scorecard();
        scorecard.addGradeBand(band("A", 500, 1000));
        scorecard.addGradeBand(band("B", 400, 499));

        assertDoesNotThrow(() -> ScorecardWritePlatformServiceImpl.validateForActivation(scorecard));
    }

    private static Scorecard scorecard() {
        return Scorecard.createDraft("AGENT", 1, "Agent", null, ScorecardType.APPLICATION, BigDecimal.ZERO);
    }

    private static ScorecardGradeBand band(final String grade, final int min, final int max) {
        return ScorecardGradeBand.create(grade, BigDecimal.valueOf(min), BigDecimal.valueOf(max), null, ScoringOutcome.APPROVE);
    }
}
