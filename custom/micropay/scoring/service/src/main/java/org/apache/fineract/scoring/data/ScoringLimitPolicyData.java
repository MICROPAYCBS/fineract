/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.data;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.scoring.domain.ScoringLimitPolicy;

public record ScoringLimitPolicyData(Long id, String code, String name, String scorecardCode, Long loanProductId, String mode,
        boolean staffOnly, Long officeId, Long customerClassId, Integer validDays, String baseCharacteristic, BigDecimal roundingUnit,
        List<Band> bands) {

    public record Band(String grade, BigDecimal multiplier, BigDecimal maxAmount) {
    }

    public static ScoringLimitPolicyData from(final ScoringLimitPolicy policy) {
        return new ScoringLimitPolicyData(policy.getId(), policy.getCode(), policy.getName(), policy.getScorecardCode(),
                policy.getLoanProductId(), policy.getMode().name(), policy.isStaffOnly(), policy.getOfficeId(), policy.getCustomerClassId(),
                policy.getValidDays(), policy.getBaseCharacteristic(), policy.getRoundingUnit(),
                policy.getBands().stream().map(band -> new Band(band.getGrade(), band.getMultiplier(), band.getMaxAmount())).toList());
    }
}
