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
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.treasury.liquidity.RatioDirection;

/** A ratio of a rule set version: numerator over denominator in percent, against a limit and a warning level. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_ratio_definition")
public class TreasuryRatioDefinition extends AbstractPersistableCustom<Long> {

    @Column(name = "rule_set_id", nullable = false)
    private Long ruleSetId;

    @Column(name = "seq", nullable = false)
    private int sequenceNumber;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 10)
    private RatioDirection direction;

    /** The regulatory minimum (MIN) or maximum (MAX), percent. */
    @Column(name = "limit_value", nullable = false, precision = 19, scale = 6)
    private BigDecimal limitValue;

    @Column(name = "warning_value", precision = 19, scale = 6)
    private BigDecimal warningValue;

    /** Whether the ratio is reported in the regulatory return. */
    @Column(name = "in_return", nullable = false)
    private boolean inReturn;

    @Column(name = "numerator_label", length = 150)
    private String numeratorLabel;

    @Column(name = "denominator_label", length = 150)
    private String denominatorLabel;

    @Column(name = "description", length = 1000)
    private String description;
}
