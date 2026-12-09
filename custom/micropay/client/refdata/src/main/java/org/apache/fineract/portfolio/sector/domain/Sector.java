/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.sector.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_sector")
@Getter
@Setter
@NoArgsConstructor
public class Sector extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "sector_code", length = 20, nullable = false, unique = true)
    private String sectorCode;

    @Column(name = "sector_name", length = 100, nullable = false)
    private String sectorName;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "risk_level", length = 20)
    private String riskLevel;

    @Column(name = "regulatory_code", length = 20)
    private String regulatoryCode;

    @Column(name = "status", length = 20, nullable = false)
    private String status = "ACTIVE";

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
