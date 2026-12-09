/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.domain;

import java.util.HashMap;
import java.util.Map;

public enum SavingsPaymentChannelStatus {

    INVALID(0, "savingsPaymentChannelStatus.invalid"), //
    ACTIVE(100, "savingsPaymentChannelStatus.active"), //
    INACTIVE(200, "savingsPaymentChannelStatus.inactive");

    private final Integer value;
    private final String code;

    private static final Map<Integer, SavingsPaymentChannelStatus> intToEnumMap = new HashMap<>();

    static {
        for (final SavingsPaymentChannelStatus type : SavingsPaymentChannelStatus.values()) {
            intToEnumMap.put(type.value, type);
        }
    }

    SavingsPaymentChannelStatus(final Integer value, final String code) {
        this.value = value;
        this.code = code;
    }

    public Integer getValue() {
        return this.value;
    }

    public String getCode() {
        return this.code;
    }

    public static SavingsPaymentChannelStatus fromInt(final Integer statusValue) {
        if (statusValue == null) {
            return INVALID;
        }
        final SavingsPaymentChannelStatus type = intToEnumMap.get(statusValue);
        return type == null ? INVALID : type;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isInactive() {
        return this == INACTIVE;
    }
}
