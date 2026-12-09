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

/** Stored and derived batch statuses. SUBMITTED is never stored. */
@Getter
@RequiredArgsConstructor
public enum TransactionBatchStatus {

    INACTIVE(0, "INACTIVE"), //
    ACTIVE(100, "ACTIVE"), //
    REJECTED(200, "REJECTED"), //
    POSTED(300, "POSTED"), //
    PARTIALLY_POSTED(400, "PARTIALLY_POSTED"), //
    SUBMITTED(-1, "SUBMITTED");

    private final Integer value;
    private final String code;

    public boolean isInactive() {
        return this == INACTIVE;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isTerminalSuccess() {
        return this == POSTED || this == PARTIALLY_POSTED;
    }

    public static TransactionBatchStatus fromInt(final Integer value) {
        return Arrays.stream(values()).filter(status -> status.value.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown batch status " + value));
    }

    public static TransactionBatchStatus fromCode(final String code) {
        return Arrays.stream(values()).filter(status -> status.code.equalsIgnoreCase(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown batch status " + code));
    }
}
