/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.authority;

import java.math.BigDecimal;
import org.apache.fineract.scoring.domain.ScoringOutcome;

/**
 * What the authority rules look at for one loan.
 *
 * @param amount
 *            the larger of the requested principal and the amount being approved
 * @param exposure
 *            {@code amount} plus the outstanding principal of the client's other active loans
 * @param grade
 *            grade of the latest scoring decision, null when the loan has none
 * @param outcome
 *            outcome that applies to the loan: the override's when one applies, otherwise the latest decision's
 * @param scoringExpected
 *            the loan's product is scored (ADVISORY or ENFORCED)
 */
public record AuthorityContext(Long loanId, Long loanProductId, String currencyCode, BigDecimal amount, BigDecimal exposure, String grade,
        ScoringOutcome outcome, boolean overridden, boolean scoringExpected) {

    public boolean hasDecision() {
        return this.outcome != null;
    }
}
