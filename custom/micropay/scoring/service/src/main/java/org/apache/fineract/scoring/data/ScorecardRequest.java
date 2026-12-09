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
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body of create and update scorecard requests.
 */
@Data
@NoArgsConstructor
public class ScorecardRequest {

    private String code;
    private String name;
    private String description;
    private String type;
    private BigDecimal basePoints;
    private List<BinRequest> bins = new ArrayList<>();
    private List<GradeBandRequest> gradeBands = new ArrayList<>();
    private List<RuleRequest> rules = new ArrayList<>();

    @Data
    @NoArgsConstructor
    public static class BinRequest {

        private String characteristic;
        private BigDecimal lower;
        private BigDecimal upper;
        private String matchValue;
        private Boolean missing;
        private BigDecimal points;
        private String reasonCode;
    }

    @Data
    @NoArgsConstructor
    public static class GradeBandRequest {

        private String grade;
        private BigDecimal minScore;
        private BigDecimal maxScore;
        private BigDecimal expectedPd;
        private String outcome;
    }

    @Data
    @NoArgsConstructor
    public static class RuleRequest {

        private String ruleType;
        private String characteristic;
        private String operator;
        private String value;
        private String outcome;
        private String reasonCode;
    }
}
