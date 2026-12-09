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
import org.apache.fineract.treasury.liquidity.AssumptionType;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;

/**
 * One behavioural assumption: a rate (percent) for a source, optionally for one product (savings or loan product, deal
 * type), one bucket, or a days band (days in arrears; for float demand the lookback days).
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_assumption")
public class TreasuryAssumption extends AbstractPersistableCustom<Long> {

    @Column(name = "assumption_set_id", nullable = false)
    private Long assumptionSetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "assumption_type", nullable = false, length = 30)
    private AssumptionType assumptionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 30)
    private LadderSourceCode source;

    @Column(name = "product_id")
    private Long productId;

    @Column(name = "bucket_code", length = 20)
    private String bucketCode;

    @Column(name = "min_days")
    private Integer minDays;

    @Column(name = "max_days")
    private Integer maxDays;

    @Column(name = "rate", nullable = false, precision = 19, scale = 6)
    private BigDecimal rate;
}
