/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.service;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChannelLimitUsage;

/**
 * Usage rows already incremented for a transaction that has not yet received an id.
 */
public record SavingsChannelLimitHold(BigDecimal amount, List<SavingsAccountChannelLimitUsage> usages) {

    public SavingsChannelLimitHold {
        usages = usages == null ? List.of() : List.copyOf(usages);
        amount = amount == null ? BigDecimal.ZERO : amount;
    }

    public static SavingsChannelLimitHold none() {
        return new SavingsChannelLimitHold(BigDecimal.ZERO, List.of());
    }

    public boolean isEmpty() {
        return this.usages.isEmpty();
    }
}
