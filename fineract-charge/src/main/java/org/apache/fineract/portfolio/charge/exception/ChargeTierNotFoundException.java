/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.charge.exception;

import java.math.BigDecimal;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class ChargeTierNotFoundException extends AbstractPlatformDomainRuleException {

    public ChargeTierNotFoundException(final Long chargeId, final BigDecimal baseAmount) {
        super("error.msg.charge.tier.not.found",
                "No charge tier matches base amount " + baseAmount + " for charge with identifier " + chargeId, chargeId, baseAmount);
    }
}
