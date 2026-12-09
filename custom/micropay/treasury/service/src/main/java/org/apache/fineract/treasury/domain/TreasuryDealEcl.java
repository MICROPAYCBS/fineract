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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/**
 * One expected credit loss calculation of a holding: exposure, PD and LGD used, the loss allowance the GL should hold,
 * and the change posted.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_deal_ecl")
public class TreasuryDealEcl extends AbstractPersistableCustom<Long> {

    @Column(name = "deal_id", nullable = false)
    private Long dealId;

    @Column(name = "sequence_number", nullable = false)
    private int sequenceNumber;

    @Column(name = "calculation_date", nullable = false)
    private LocalDate calculationDate;

    @Column(name = "stage", nullable = false)
    private int stage;

    /** JOB, ON_DEMAND, STAGE_CHANGE or RELEASE. */
    @Column(name = "trigger_type", nullable = false, length = 20)
    private String triggerType;

    @Column(name = "exposure", nullable = false, precision = 19, scale = 6)
    private BigDecimal exposure;

    @Column(name = "pd", precision = 19, scale = 6)
    private BigDecimal pd;

    @Column(name = "lgd", precision = 19, scale = 6)
    private BigDecimal lgd;

    /** Where PD and LGD came from: the parameter row's rating code, MANUAL, or MANUAL_ECL. */
    @Column(name = "basis", length = 60)
    private String basis;

    @Column(name = "ecl", nullable = false, precision = 19, scale = 6)
    private BigDecimal ecl;

    @Column(name = "ecl_change", nullable = false, precision = 19, scale = 6)
    private BigDecimal eclChange;

    @Column(name = "transaction_id", length = 50)
    private String transactionId;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
