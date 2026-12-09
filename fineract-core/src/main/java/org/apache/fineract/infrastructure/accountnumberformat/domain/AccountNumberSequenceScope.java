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

public enum AccountNumberSequenceScope {

    GLOBAL(1, "accountNumberSequenceScope.global"), //
    OFFICE(2, "accountNumberSequenceScope.office"), //
    OFFICE_PRODUCT(3, "accountNumberSequenceScope.officeProduct"); //

    private final Integer value;
    private final String code;

    AccountNumberSequenceScope(final Integer value, final String code) {
        this.value = value;
        this.code = code;
    }

    public Integer getValue() {
        return this.value;
    }

    public String getCode() {
        return this.code;
    }

    private static final Map<Integer, AccountNumberSequenceScope> intToEnumMap = new HashMap<>();

    static {
        for (final AccountNumberSequenceScope scope : AccountNumberSequenceScope.values()) {
            intToEnumMap.put(scope.value, scope);
        }
    }

    public static AccountNumberSequenceScope fromInt(final Integer value) {
        if (value == null) {
            return null;
        }
        return intToEnumMap.get(value);
    }
}
