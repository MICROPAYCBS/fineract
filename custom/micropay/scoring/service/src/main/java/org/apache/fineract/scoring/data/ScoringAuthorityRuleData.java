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
import java.util.Arrays;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.scoring.domain.ScoringAuthorityRule;

public record ScoringAuthorityRuleData(Long id, String taskPermissionCode, String stageCode, String description, Long loanProductId,
        String currencyCode, BigDecimal minAmount, BigDecimal maxAmount, BigDecimal minExposure, BigDecimal maxExposure,
        List<String> grades, List<String> outcomes, Boolean overridden) {

    public static ScoringAuthorityRuleData from(final ScoringAuthorityRule rule) {
        return new ScoringAuthorityRuleData(rule.getId(), rule.getTaskPermissionCode(), rule.getStageCode(), rule.getDescription(),
                rule.getLoanProductId(), rule.getCurrencyCode(), rule.getMinAmount(), rule.getMaxAmount(), rule.getMinExposure(),
                rule.getMaxExposure(), split(rule.getGrades()), split(rule.getOutcomes()), rule.getOverridden());
    }

    private static List<String> split(final String csv) {
        return StringUtils.isBlank(csv) ? List.of() : Arrays.asList(csv.split(","));
    }
}
