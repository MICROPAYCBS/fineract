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

import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.domain.TreasuryRunRepricingBucketRepository;
import org.apache.fineract.treasury.domain.TreasuryRunRepricingShockRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class RepricingGapLimitEvaluator extends RepricingLimitEvaluator {

    public RepricingGapLimitEvaluator(final TreasuryRunRepository runRepository,
            final TreasuryRunRepricingBucketRepository bucketRepository, final TreasuryRunRepricingShockRepository shockRepository) {
        super(runRepository, bucketRepository, shockRepository);
    }

    @Override
    public LimitMetric metric() {
        return LimitMetric.REPRICING_GAP_PCT;
    }
}
