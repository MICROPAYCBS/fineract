/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.fineract.infrastructure.accountnumberformat.domain.CheckDigitAlgorithm;
import org.junit.jupiter.api.Test;

public class CheckDigitCalculatorTest {

    @Test
    public void normalizesSegmentValues() {
        assertThat(CheckDigitCalculator.normalizeSegmentValue("1", 3, true)).isEqualTo("001");
        assertThat(CheckDigitCalculator.normalizeSegmentValue("SAVINGS", 2, false)).isEqualTo("SA");
        assertThat(CheckDigitCalculator.normalizeSegmentValue("S", 2, false)).isEqualTo("S0");
    }

    @Test
    public void calculatesLuhnCheckDigit() {
        assertThat(CheckDigitCalculator.calculate(CheckDigitAlgorithm.LUHN, "7992739871")).isEqualTo("3");
        assertThat(CheckDigitCalculator.calculate(CheckDigitAlgorithm.LUHN, "7992739871A")).isEqualTo("3");
    }

    @Test
    public void mod11RemainderOneIsZero() {
        assertThat(CheckDigitCalculator.calculate(CheckDigitAlgorithm.MOD11, "6")).isEqualTo("0");
    }
}
