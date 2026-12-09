/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class SavingsProductDateException extends AbstractPlatformDomainRuleException {

    public SavingsProductDateException(final Object... defaultUserMessageArgs) {
        super("error.msg.savings.product.close.date.cannot.be.before.start.date",
                "Savings product close date cannot be before the start date", defaultUserMessageArgs);
    }

}
