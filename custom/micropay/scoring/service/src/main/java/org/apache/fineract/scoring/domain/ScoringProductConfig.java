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
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * Which scorecard (by code, so a new active version applies without reconfiguration) scores applications for a loan
 * product, and whether the decision is advisory or enforced.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_scoring_product_config")
public class ScoringProductConfig extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "loan_product_id", nullable = false)
    private Long loanProductId;

    @Column(name = "scorecard_code", nullable = false, length = 100)
    private String scorecardCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "scoring_mode", nullable = false, length = 20)
    private ScoringMode mode;

    public static ScoringProductConfig create(final Long loanProductId, final String scorecardCode, final ScoringMode mode) {
        final ScoringProductConfig config = new ScoringProductConfig();
        config.setLoanProductId(loanProductId);
        config.setScorecardCode(scorecardCode);
        config.setMode(mode);
        return config;
    }
}
