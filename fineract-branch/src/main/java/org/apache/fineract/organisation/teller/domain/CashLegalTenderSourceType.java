/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.domain;

public enum CashLegalTenderSourceType {

    CASHIER_TXN(1), SAVINGS_TXN(2);

    private final int id;

    CashLegalTenderSourceType(final int id) {
        this.id = id;
    }

    public int getId() {
        return this.id;
    }

    public static CashLegalTenderSourceType fromInt(final int id) {
        for (CashLegalTenderSourceType type : values()) {
            if (type.id == id) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown cash legal tender source type id: " + id);
    }
}
