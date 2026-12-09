/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.domain;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TransactionBatchSide {

    DEBIT(1, "DEBIT"), //
    CREDIT(2, "CREDIT");

    private final Integer value;
    private final String code;

    public boolean isDebit() {
        return this == DEBIT;
    }

    public static TransactionBatchSide fromInt(final Integer value) {
        return Arrays.stream(values()).filter(side -> side.value.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown side " + value));
    }

    public static TransactionBatchSide fromCode(final String code) {
        return Arrays.stream(values()).filter(side -> side.code.equalsIgnoreCase(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown side " + code));
    }
}
