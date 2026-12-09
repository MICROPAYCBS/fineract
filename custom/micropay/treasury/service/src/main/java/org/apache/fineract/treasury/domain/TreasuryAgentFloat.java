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
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * An agent's float: the client, the savings account that holds the float, its minimum and maximum, and the treasury
 * account on the other side of top-ups and sweeps.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_agent_float")
public class TreasuryAgentFloat extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "savings_account_id", nullable = false)
    private Long savingsAccountId;

    @Column(name = "treasury_account_id", nullable = false)
    private Long treasuryAccountId;

    @Column(name = "min_float", precision = 19, scale = 6)
    private BigDecimal minFloat;

    @Column(name = "max_float", precision = 19, scale = 6)
    private BigDecimal maxFloat;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TreasuryAgentFloatStatus status;

    public boolean isActive() {
        return this.status == TreasuryAgentFloatStatus.ACTIVE;
    }
}
