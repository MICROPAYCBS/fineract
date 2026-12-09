/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.limits;

import java.time.LocalDate;
import org.apache.fineract.treasury.domain.TreasuryRun;

/**
 * One evaluation: the date, the currency and the office (none for the institution), with the scope's ladder and ratios
 * runs when there are any.
 */
public record EvaluationContext(LocalDate asOfDate, String currencyCode, Long officeId, TreasuryRun ladderRun, TreasuryRun ratiosRun,
        int scale) {

    public boolean isInstitution() {
        return this.officeId == null;
    }
}
