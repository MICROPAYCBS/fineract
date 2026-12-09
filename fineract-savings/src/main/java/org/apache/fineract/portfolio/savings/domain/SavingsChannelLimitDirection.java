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

public enum SavingsChannelLimitDirection {

    DEBIT, CREDIT;

    public static SavingsChannelLimitDirection fromCode(final String code) {
        if (code == null) {
            return null;
        }
        for (final SavingsChannelLimitDirection direction : values()) {
            if (direction.name().equalsIgnoreCase(code.trim())) {
                return direction;
            }
        }
        return null;
    }
}
