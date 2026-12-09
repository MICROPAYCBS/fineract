/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.domain;

import lombok.Getter;

@Getter
public enum Gender {

    MALE(1, "gender.male", "Male"), //
    FEMALE(2, "gender.female", "Female"); //

    private final Integer value;
    private final String code;
    private final String label;

    Gender(final Integer value, final String code, final String label) {
        this.value = value;
        this.code = code;
        this.label = label;
    }

    public static Gender fromInt(final Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case 1 -> MALE;
            case 2 -> FEMALE;
            default -> null;
        };
    }

    @Override
    public String toString() {
        return this.label;
    }
}
