/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.exception;

import java.math.BigDecimal;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class ScoringLimitExceededException extends AbstractPlatformDomainRuleException {

    public ScoringLimitExceededException(final Long loanId, final String policyCode, final BigDecimal limit, final BigDecimal used,
            final BigDecimal amount) {
        super("error.msg.scoring.limit.exceeded", "Loan " + loanId + " of " + amount + " exceeds the pre-approved limit under " + policyCode
                + ": limit " + limit + ", already used " + used, loanId, policyCode, limit, used, amount);
    }

    public ScoringLimitExceededException(final Long loanId, final String policyCode) {
        super("error.msg.scoring.limit.missing",
                "Loan " + loanId + " needs a current pre-approved limit under " + policyCode + " and the client has none", loanId,
                policyCode);
    }
}
