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

public enum LegalTenderType {

    NOTE(1, "NOTE"), COIN(2, "COIN");

    private final int id;
    private final String code;

    LegalTenderType(final int id, final String code) {
        this.id = id;
        this.code = code;
    }

    public int getId() {
        return this.id;
    }

    public String getCode() {
        return this.code;
    }

    public static LegalTenderType fromInt(final int id) {
        for (LegalTenderType type : values()) {
            if (type.id == id) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown legal tender type id: " + id);
    }

    public static LegalTenderType fromCode(final String code) {
        for (LegalTenderType type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown legal tender type code: " + code);
    }
}
