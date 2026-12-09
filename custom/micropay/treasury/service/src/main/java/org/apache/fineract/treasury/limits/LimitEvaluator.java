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

import java.util.List;
import org.apache.fineract.treasury.domain.TreasuryLimit;

/** Observes the values of one metric for a limit: one observation per subject. */
public interface LimitEvaluator {

    LimitMetric metric();

    List<Observation> observe(TreasuryLimit limit, EvaluationContext context);
}
