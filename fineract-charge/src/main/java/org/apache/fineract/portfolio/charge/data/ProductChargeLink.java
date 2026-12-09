/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.charge.data;

import java.math.BigDecimal;
import org.apache.fineract.portfolio.charge.domain.Charge;

/**
 * Charge linked to a loan/savings product, with optional product-level amount override.
 */
public record ProductChargeLink(Charge charge, BigDecimal amount) {

    public Long chargeId() {
        return charge.getId();
    }

    public BigDecimal effectiveAmount() {
        return amount != null ? amount : charge.getAmount();
    }
}
