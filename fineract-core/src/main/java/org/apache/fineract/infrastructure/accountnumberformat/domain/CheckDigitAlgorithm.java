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

import java.util.HashMap;
import java.util.Map;

public enum CheckDigitAlgorithm {

    NONE(0, "checkDigitAlgorithm.none"), //
    LUHN(1, "checkDigitAlgorithm.luhn"), //
    MOD10(2, "checkDigitAlgorithm.mod10"), //
    MOD11(3, "checkDigitAlgorithm.mod11"); //

    private final Integer value;
    private final String code;

    CheckDigitAlgorithm(final Integer value, final String code) {
        this.value = value;
        this.code = code;
    }

    public Integer getValue() {
        return this.value;
    }

    public String getCode() {
        return this.code;
    }

    private static final Map<Integer, CheckDigitAlgorithm> intToEnumMap = new HashMap<>();

    static {
        for (final CheckDigitAlgorithm algorithm : CheckDigitAlgorithm.values()) {
            intToEnumMap.put(algorithm.value, algorithm);
        }
    }

    public static CheckDigitAlgorithm fromInt(final Integer value) {
        if (value == null) {
            return NONE;
        }
        final CheckDigitAlgorithm algorithm = intToEnumMap.get(value);
        return algorithm != null ? algorithm : NONE;
    }
}
