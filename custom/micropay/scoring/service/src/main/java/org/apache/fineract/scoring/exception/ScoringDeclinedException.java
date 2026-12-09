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

import java.util.List;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * Thrown from the loan approval listener when an enforced scorecard declines the loan. Throwing rolls the approval
 * back; the decision itself is kept because it is saved in its own transaction.
 */
public class ScoringDeclinedException extends AbstractPlatformDomainRuleException {

    public ScoringDeclinedException(final Long loanId, final Long decisionId, final List<String> reasonCodes) {
        super("error.msg.scoring.loan.declined", "Loan " + loanId + " is stopped by credit scoring: decision " + decisionId
                + " is DECLINE (" + String.join(", ", reasonCodes) + ")", loanId, decisionId, reasonCodes);
    }
}
