/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.industry.data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class IndustryData implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    private Long id;
    private String industryCode;
    private String industryName;
    private String description;
    private Long sectorId;
    private String sectorName;
    private String regulatoryCode;
    private String riskLevel;
    private String amlRiskLevel;
    private String creditRiskLevel;
    private Boolean priorityIndustry;
    private Boolean prohibitedIndustry;
    private Boolean requiresEdd;
    private BigDecimal exposureLimit;
    private BigDecimal expectedTurnoverMin;
    private BigDecimal expectedTurnoverMax;
    private String status;
}
