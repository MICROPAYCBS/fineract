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
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class ScoringLimitPolicyRequest {

    private String code;
    private String name;
    private String scorecardCode;
    private Long loanProductId;
    private String mode;
    private Boolean staffOnly;
    private Long officeId;
    private Long customerClassId;
    private Integer validDays;
    private String baseCharacteristic;
    private BigDecimal roundingUnit;
    private List<BandRequest> bands;

    @Data
    @NoArgsConstructor
    public static class BandRequest {

        private String grade;
        private BigDecimal multiplier;
        private BigDecimal maxAmount;
    }
}
