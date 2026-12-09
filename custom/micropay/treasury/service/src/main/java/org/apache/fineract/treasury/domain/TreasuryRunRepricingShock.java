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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/** The change in net interest income over twelve months of a REPRICING run for a parallel rate shock. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_run_repricing_shock")
public class TreasuryRunRepricingShock extends AbstractPersistableCustom<Long> {

    @Column(name = "run_id", nullable = false)
    private Long runId;

    /** Basis points, up or down. */
    @Column(name = "shock_bp", nullable = false)
    private int shockBp;

    @Column(name = "delta_nii", nullable = false, precision = 19, scale = 6)
    private BigDecimal deltaNii;

    /** The loss as a percentage of core capital. */
    @Column(name = "ear_percent", precision = 19, scale = 6)
    private BigDecimal earPercent;
}
