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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;

public final class StructuredAccountNumberFormatEnumerations {

    private StructuredAccountNumberFormatEnumerations() {}

    public static List<EnumOptionData> sequenceScopeOptions() {
        final List<EnumOptionData> options = new ArrayList<>();
        for (final AccountNumberSequenceScope scope : AccountNumberSequenceScope.values()) {
            options.add(new EnumOptionData(scope.getValue().longValue(), scope.getCode(), scope.name()));
        }
        return options;
    }

    public static List<EnumOptionData> checkDigitAlgorithmOptions() {
        final List<EnumOptionData> options = new ArrayList<>();
        for (final CheckDigitAlgorithm algorithm : CheckDigitAlgorithm.values()) {
            options.add(new EnumOptionData(algorithm.getValue().longValue(), algorithm.getCode(), algorithm.name()));
        }
        return options;
    }

    public static List<String> segmentTokenOptions() {
        return Arrays.asList("officeCode", "regionCode", "branchType", "productCode", "clientTypeCode", "entityTypeCode", "sequence",
                "checkDigit");
    }

    public static EnumOptionData sequenceScope(final Integer value) {
        final AccountNumberSequenceScope scope = AccountNumberSequenceScope.fromInt(value);
        if (scope == null) {
            return null;
        }
        return new EnumOptionData(scope.getValue().longValue(), scope.getCode(), scope.name());
    }

    public static EnumOptionData checkDigitAlgorithm(final Integer value) {
        final CheckDigitAlgorithm algorithm = CheckDigitAlgorithm.fromInt(value);
        return new EnumOptionData(algorithm.getValue().longValue(), algorithm.getCode(), algorithm.name());
    }
}
