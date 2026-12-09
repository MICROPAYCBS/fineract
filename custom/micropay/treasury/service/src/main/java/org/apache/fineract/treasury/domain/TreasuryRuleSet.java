/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.treasury.liquidity.ConfigStatus;
import org.apache.fineract.treasury.liquidity.ReturnFrequency;

/**
 * A regulatory regime (for example {@code BOU_MDI_2004}), versioned: its ladder buckets now, its ratios and liquid
 * asset rules from P3.2. One rule set is the default the nightly run uses.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_rule_set")
public class TreasuryRuleSet extends AbstractPersistableCustom<Long> {

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ConfigStatus status;

    @Column(name = "is_default", nullable = false)
    private boolean defaultSet;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_frequency", length = 20)
    private ReturnFrequency returnFrequency;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "last_edited_by")
    private Long lastEditedBy;

    @Column(name = "activated_by")
    private Long activatedBy;

    @Column(name = "activated_on_date")
    private LocalDate activatedOnDate;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
