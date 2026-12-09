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

import org.apache.fineract.treasury.domain.TreasuryRunTrustLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunTrustRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TrustBankConcentrationLimitEvaluator extends TrustLimitEvaluator {

    public TrustBankConcentrationLimitEvaluator(final JdbcTemplate jdbcTemplate, final TreasuryRunTrustRepository trustRepository,
            final TreasuryRunTrustLineRepository lineRepository) {
        super(jdbcTemplate, trustRepository, lineRepository);
    }

    @Override
    public LimitMetric metric() {
        return LimitMetric.TRUST_BANK_CONCENTRATION;
    }
}
