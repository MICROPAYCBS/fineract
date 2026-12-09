/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "m_gl_balance_snapshot")
@Getter
@Setter
@NoArgsConstructor
public class GlBalanceSnapshot {

    @EmbeddedId
    private GlBalanceSnapshotId id;

    @Column(name = "closing_balance_base", nullable = false)
    private BigDecimal closingBalanceBase;

    @Column(name = "closing_balance_foreign", nullable = false)
    private BigDecimal closingBalanceForeign;

    @Column(name = "is_sealed", nullable = false)
    private boolean sealed;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
