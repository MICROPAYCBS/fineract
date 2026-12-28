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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.scoring.domain.ScoringLimitBand;
import org.apache.fineract.scoring.domain.ScoringLimitPolicy;
import org.apache.fineract.scoring.domain.ScoringOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Agent float loans: grade A gets twice the average monthly deposits up to UGX 5m, grade B once up to 2m, grade C a
 * flat 500k, grades D and E nothing. Limits are rounded down to 10,000.
 */
class LimitCalculatorTest {

    private static final String BASE = "SAVINGS_MONTHLY_DEPOSITS_6M";

    private ScoringLimitPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new ScoringLimitPolicy();
        policy.setBaseCharacteristic(BASE);
        policy.setRoundingUnit(new BigDecimal("10000"));
        policy.addBand(ScoringLimitBand.create("A", new BigDecimal("2"), new BigDecimal("5000000")));
        policy.addBand(ScoringLimitBand.create("B", BigDecimal.ONE, new BigDecimal("2000000")));
        policy.addBand(ScoringLimitBand.create("C", null, new BigDecimal("500000")));
    }

    @Test
    void multiplierOfBaseIsRoundedDown() {
        assertEquals(0, new BigDecimal("2460000").compareTo(calculate("A", ScoringOutcome.APPROVE, "1234567")));
    }

    @Test
    void bandMaximumCapsTheLimit() {
        assertEquals(0, new BigDecimal("5000000").compareTo(calculate("A", ScoringOutcome.APPROVE, "9000000")));
        assertEquals(0, new BigDecimal("2000000").compareTo(calculate("b", ScoringOutcome.APPROVE, "9000000")));
    }

    @Test
    void bandWithoutMultiplierGivesItsMaximum() {
        assertEquals(0, new BigDecimal("500000").compareTo(calculate("C", ScoringOutcome.REFER, "100")));
    }

    @Test
    void gradeWithoutBandGetsNothing() {
        assertEquals(0, BigDecimal.ZERO.compareTo(calculate("D", ScoringOutcome.APPROVE, "9000000")));
        assertEquals(0, BigDecimal.ZERO.compareTo(calculate(null, ScoringOutcome.REFER, "9000000")));
    }

    @Test
    void declineGetsNothingWhateverTheGrade() {
        assertEquals(0, BigDecimal.ZERO.compareTo(calculate("A", ScoringOutcome.DECLINE, "9000000")));
    }

    @Test
    void missingBaseGetsNothing() {
        assertEquals(0, BigDecimal.ZERO.compareTo(calculate("A", ScoringOutcome.APPROVE, null)));
    }

    private BigDecimal calculate(final String grade, final ScoringOutcome outcome, final String base) {
        final Map<String, Object> inputs = new HashMap<>();
        inputs.put(BASE, base == null ? null : new BigDecimal(base));
        return LimitCalculator.calculate(policy, grade, outcome, inputs);
    }

    @Test
    void aBaseOfZeroOrLessGetsNothing() {
        assertEquals(0, BigDecimal.ZERO.compareTo(calculate("A", ScoringOutcome.APPROVE, "0")));
        assertEquals(0, BigDecimal.ZERO.compareTo(calculate("A", ScoringOutcome.APPROVE, "-5")));
    }

    @Test
    void withoutARoundingUnitTheLimitIsCutToCents() {
        for (final BigDecimal unit : new BigDecimal[] { null, BigDecimal.ZERO }) {
            policy.setRoundingUnit(unit);
            assertEquals(new BigDecimal("2.46"), calculate("A", ScoringOutcome.APPROVE, "1.2345"));
        }
    }

    @Test
    void withoutABaseTheMaximumIsTheLimit() {
        policy.setBaseCharacteristic(null);
        assertEquals(0, new BigDecimal("5000000").compareTo(calculate("A", ScoringOutcome.APPROVE, "1")));
    }

    @Test
    void theWorseOutcomeCounts() {
        assertEquals(ScoringOutcome.DECLINE, ScoringOutcome.worst(ScoringOutcome.DECLINE, ScoringOutcome.REFER));
        assertEquals(ScoringOutcome.REFER, ScoringOutcome.worst(ScoringOutcome.APPROVE, ScoringOutcome.REFER));
        assertEquals(ScoringOutcome.REFER, ScoringOutcome.worst(null, ScoringOutcome.REFER));
        assertEquals(ScoringOutcome.REFER, ScoringOutcome.worst(ScoringOutcome.REFER, null));
    }
}
