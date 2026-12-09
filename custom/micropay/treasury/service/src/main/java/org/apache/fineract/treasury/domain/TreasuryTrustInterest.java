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
 * Interest earned on trust assets on a date: a trust deal's accrual, or bank interest credited to the trust interest
 * GL.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_trust_interest")
public class TreasuryTrustInterest extends AbstractPersistableCustom<Long> {

    @Column(name = "interest_date", nullable = false)
    private LocalDate interestDate;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(name = "source", nullable = false, length = 20)
    private String source;

    @Column(name = "deal_id")
    private Long dealId;

    @Column(name = "gl_account_id")
    private Long glAccountId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 6)
    private BigDecimal amount;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
