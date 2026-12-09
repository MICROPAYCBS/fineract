/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.repricing;

import java.util.List;
import org.apache.fineract.treasury.liquidity.LadderContext;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;

/**
 * A source of repricing positions, beside the ladder's sources: the same context (date, currency, scope, buckets,
 * assumptions) but principal outstanding by repricing date instead of cash flows. Each is a bean.
 */
public interface RepricingSource {

    LadderSourceCode code();

    List<RepricingPosition> positions(LadderContext context);
}
