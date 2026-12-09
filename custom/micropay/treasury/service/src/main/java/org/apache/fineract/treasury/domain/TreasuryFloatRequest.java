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
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * A top-up or sweep of an agent's float. Executing it makes the upstream savings deposit or withdrawal, whose
 * transaction id is kept here.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_float_request")
public class TreasuryFloatRequest extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "agent_float_id", nullable = false)
    private Long agentFloatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 20)
    private TreasuryFloatRequestType requestType;

    @Column(name = "amount", nullable = false, precision = 19, scale = 6)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TreasuryFloatRequestStatus status;

    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_on_date")
    private LocalDate approvedOnDate;

    @Column(name = "executed_by")
    private Long executedBy;

    @Column(name = "executed_on_date")
    private LocalDate executedOnDate;

    @Column(name = "savings_transaction_id")
    private Long savingsTransactionId;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancelled_on_date")
    private LocalDate cancelledOnDate;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "reversed_by")
    private Long reversedBy;

    @Column(name = "reversed_on_date")
    private LocalDate reversedOnDate;

    @Column(name = "reversal_reason", length = 500)
    private String reversalReason;
}
