/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.industry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_industry")
@Getter
@Setter
@NoArgsConstructor
public class Industry extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "industry_code", length = 20, nullable = false, unique = true)
    private String industryCode;

    @Column(name = "industry_name", length = 100, nullable = false)
    private String industryName;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "sector_id")
    private Long sectorId;

    @Column(name = "regulatory_code", length = 30)
    private String regulatoryCode;

    @Column(name = "risk_level", length = 20)
    private String riskLevel;

    @Column(name = "aml_risk_level", length = 20)
    private String amlRiskLevel;

    @Column(name = "credit_risk_level", length = 20)
    private String creditRiskLevel;

    @Column(name = "priority_industry_flag", length = 1)
    private String priorityIndustryFlag = "N";

    @Column(name = "prohibited_industry_flag", length = 1)
    private String prohibitedIndustryFlag = "N";

    @Column(name = "requires_edd", length = 1)
    private String requiresEdd = "N";

    @Column(name = "exposure_limit", precision = 18, scale = 2)
    private BigDecimal exposureLimit;

    @Column(name = "expected_turnover_min", precision = 18, scale = 2)
    private BigDecimal expectedTurnoverMin;

    @Column(name = "expected_turnover_max", precision = 18, scale = 2)
    private BigDecimal expectedTurnoverMax;

    @Column(name = "status", length = 20, nullable = false)
    private String status = "ACTIVE";

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
