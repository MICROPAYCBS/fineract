/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public final class StructuredAccountNumberRuleDefaults {

    private final String formatPattern;
    private final AccountNumberSequenceScope sequenceScope;
    private final CheckDigitAlgorithm checkDigitAlgorithm;

    public static StructuredAccountNumberRuleDefaults forEntityType(final EntityAccountType entityAccountType) {
        return switch (entityAccountType) {
            case CLIENT -> new StructuredAccountNumberRuleDefaults("{officeCode:3}{clientTypeCode:1}{sequence:8}{checkDigit:1}",
                    AccountNumberSequenceScope.OFFICE, CheckDigitAlgorithm.LUHN);
            case LOAN, SAVINGS, SHARES, WORKING_CAPITAL_LOAN ->
                new StructuredAccountNumberRuleDefaults("{officeCode:3}{productCode:2}{sequence:9}{checkDigit:1}",
                        AccountNumberSequenceScope.OFFICE_PRODUCT, CheckDigitAlgorithm.LUHN);
            case GROUP, CENTER -> new StructuredAccountNumberRuleDefaults("{officeCode:3}{entityTypeCode:1}{sequence:7}{checkDigit:1}",
                    AccountNumberSequenceScope.OFFICE, CheckDigitAlgorithm.LUHN);
        };
    }
}
