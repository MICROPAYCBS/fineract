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

import static org.apache.fineract.treasury.api.TreasuryApiConstants.MODULE_ENABLED_PROPERTY;

import org.apache.fineract.treasury.service.TreasuryFxConfig;
import org.apache.fineract.treasury.service.TreasuryFxPositionService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FxAggregateNopLimitEvaluator extends FxNopLimitEvaluator {

    public FxAggregateNopLimitEvaluator(final TreasuryFxPositionService positionService, final TreasuryFxConfig fxConfig) {
        super(positionService, fxConfig);
    }

    @Override
    public LimitMetric metric() {
        return LimitMetric.FX_AGGREGATE_NOP;
    }
}
