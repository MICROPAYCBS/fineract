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
public enum TransactionBatchPostingStatus {

    POSTED(100, "POSTED"), //
    SUSPENDED(200, "SUSPENDED"), //
    REPAIRED(300, "REPAIRED");

    private final Integer value;
    private final String code;

    public boolean isSuspended() {
        return this == SUSPENDED;
    }

    public static TransactionBatchPostingStatus fromInt(final Integer value) {
        return Arrays.stream(values()).filter(status -> status.value.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown posting status " + value));
    }
}
