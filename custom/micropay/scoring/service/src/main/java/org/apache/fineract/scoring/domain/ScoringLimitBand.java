/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/**
 * The limit for one grade: {@code multiplier} times the policy's base characteristic, capped at {@code maxAmount}, or
 * {@code maxAmount} itself when there is no multiplier. A grade with no band gets no limit.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_scoring_limit_band")
public class ScoringLimitBand extends AbstractPersistableCustom<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_id", nullable = false)
    private ScoringLimitPolicy policy;

    @Column(name = "grade", nullable = false, length = 10)
    private String grade;

    @Column(name = "multiplier", precision = 19, scale = 6)
    private BigDecimal multiplier;

    @Column(name = "max_amount", nullable = false, precision = 19, scale = 6)
    private BigDecimal maxAmount;

    public static ScoringLimitBand create(final String grade, final BigDecimal multiplier, final BigDecimal maxAmount) {
        final ScoringLimitBand band = new ScoringLimitBand();
        band.setGrade(grade);
        band.setMultiplier(multiplier);
        band.setMaxAmount(maxAmount);
        return band;
    }
}
