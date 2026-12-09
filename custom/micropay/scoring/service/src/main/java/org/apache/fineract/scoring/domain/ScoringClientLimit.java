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
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * A client's pre-approved limit under one policy, from one behavioural decision. An amount of zero is a real answer:
 * the client was scored and does not qualify.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_scoring_client_limit")
public class ScoringClientLimit extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "policy_id", nullable = false)
    private Long policyId;

    @Column(name = "loan_product_id", nullable = false)
    private Long loanProductId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 6)
    private BigDecimal amount;

    @Column(name = "grade", length = 10)
    private String grade;

    @Column(name = "decision_id", nullable = false)
    private Long decisionId;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_to", nullable = false)
    private LocalDate validTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ScoringLimitStatus status;

    public boolean isValidOn(final LocalDate date) {
        return this.status == ScoringLimitStatus.ACTIVE && !date.isBefore(this.validFrom) && !date.isAfter(this.validTo);
    }
}
