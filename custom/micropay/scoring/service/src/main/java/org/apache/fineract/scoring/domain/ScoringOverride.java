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
 * A person changing the outcome of a scoring decision, with a reason from the {@code ScoringOverrideReason} code. The
 * latest override of a loan applies until the loan is scored again on submission or on request; the re-scoring that
 * runs at approval keeps it.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_scoring_override")
public class ScoringOverride extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "decision_id", nullable = false)
    private Long decisionId;

    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_outcome", nullable = false, length = 20)
    private ScoringOutcome fromOutcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_outcome", nullable = false, length = 20)
    private ScoringOutcome toOutcome;

    @Column(name = "reason_cv_id", nullable = false)
    private Long reasonCodeValueId;

    @Column(name = "comment", length = 1000)
    private String comment;
}
