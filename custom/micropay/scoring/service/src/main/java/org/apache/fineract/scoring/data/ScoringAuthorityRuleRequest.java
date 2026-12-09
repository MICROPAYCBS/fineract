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
public class ScoringAuthorityRuleRequest {

    private String taskPermissionCode;
    private String stageCode;
    private String description;
    private Long loanProductId;
    private String currencyCode;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    private BigDecimal minExposure;
    private BigDecimal maxExposure;
    private List<String> grades;
    private List<String> outcomes;
    private Boolean overridden;
}
