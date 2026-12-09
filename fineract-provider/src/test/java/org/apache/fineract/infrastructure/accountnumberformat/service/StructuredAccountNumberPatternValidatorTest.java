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

import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberSequenceScope;
import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.apache.fineract.infrastructure.accountnumberformat.domain.StructuredAccountNumberRuleDefaults;
import org.junit.jupiter.api.Test;

public class StructuredAccountNumberPatternValidatorTest {

    @Test
    public void defaultPatternsAreValid() {
        for (final EntityAccountType type : EntityAccountType.values()) {
            final StructuredAccountNumberRuleDefaults defaults = StructuredAccountNumberRuleDefaults.forEntityType(type);
            assertThat(StructuredAccountNumberPatternValidator.validate(type, defaults.getFormatPattern(), defaults.getSequenceScope()))
                    .isEmpty();
        }
    }

    @Test
    public void checkDigitMustBeLastAndSequenceIsRequired() {
        assertThat(StructuredAccountNumberPatternValidator.validate(EntityAccountType.CLIENT, "{checkDigit:1}{sequence:4}",
                AccountNumberSequenceScope.GLOBAL)).isNotEmpty();
        assertThat(StructuredAccountNumberPatternValidator.validate(EntityAccountType.CLIENT, "{officeCode:3}",
                AccountNumberSequenceScope.GLOBAL)).isNotEmpty();
    }

    @Test
    public void officeScopeMustPrintTheOfficeCode() {
        assertThat(StructuredAccountNumberPatternValidator.validate(EntityAccountType.CLIENT, "{sequence:4}",
                AccountNumberSequenceScope.OFFICE)).isNotEmpty();
    }
}
