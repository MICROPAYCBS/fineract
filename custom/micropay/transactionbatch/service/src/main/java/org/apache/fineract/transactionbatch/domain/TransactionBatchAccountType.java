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
public enum TransactionBatchAccountType {

    GL_ACCOUNT(1, "GL"), //
    SAVINGS_ACCOUNT(2, "CUSTOMER");

    private final Integer value;
    private final String code;

    public boolean isGl() {
        return this == GL_ACCOUNT;
    }

    public boolean isSavings() {
        return this == SAVINGS_ACCOUNT;
    }

    public static TransactionBatchAccountType fromInt(final Integer value) {
        return Arrays.stream(values()).filter(type -> type.value.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown account type " + value));
    }

    public static TransactionBatchAccountType fromCode(final String code) {
        if (code == null) {
            throw new IllegalArgumentException("Account type is required");
        }
        final String normalised = code.trim();
        if ("GL".equalsIgnoreCase(normalised) || "GL_ACCOUNT".equalsIgnoreCase(normalised) || "GL ACCOUNT".equalsIgnoreCase(normalised)) {
            return GL_ACCOUNT;
        }
        if ("CUSTOMER".equalsIgnoreCase(normalised) || "SAVINGS".equalsIgnoreCase(normalised)
                || "SAVINGS_ACCOUNT".equalsIgnoreCase(normalised) || "CUSTOMER ACCOUNT".equalsIgnoreCase(normalised)) {
            return SAVINGS_ACCOUNT;
        }
        throw new IllegalArgumentException("Unknown account type " + code);
    }
}
