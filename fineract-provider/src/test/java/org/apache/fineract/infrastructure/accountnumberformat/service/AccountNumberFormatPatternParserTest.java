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

import java.util.List;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberFormatPatternParser.FormatSegment;
import org.junit.jupiter.api.Test;

public class AccountNumberFormatPatternParserTest {

    @Test
    public void parsesStructuredPatternSegments() {
        final List<FormatSegment> segments = AccountNumberFormatPatternParser
                .parse("{officeCode:3}{productCode:2}{sequence:9}{checkDigit:1}");
        assertThat(segments).hasSize(4);
        assertThat(segments.get(0).getToken()).isEqualTo("officeCode");
        assertThat(segments.get(0).getWidth()).isEqualTo(3);
        assertThat(segments.get(3).isCheckDigit()).isTrue();
    }

    @Test
    public void detectsOfficeCodeRequirement() {
        assertThat(AccountNumberFormatPatternParser.requiresOfficeCode("{officeCode:3}{sequence:5}")).isTrue();
        assertThat(AccountNumberFormatPatternParser.requiresOfficeCode("{sequence:5}")).isFalse();
    }
}
