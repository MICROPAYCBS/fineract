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

/** The figures of a TRUST_RECON run. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_run_trust")
public class TreasuryRunTrust extends AbstractPersistableCustom<Long> {

    @Column(name = "run_id", nullable = false)
    private Long runId;

    @Column(name = "emoney_source", nullable = false, length = 20)
    private String emoneySource;

    @Column(name = "emoney_customers", precision = 19, scale = 6)
    private BigDecimal emoneyCustomers;

    @Column(name = "emoney_agents", precision = 19, scale = 6)
    private BigDecimal emoneyAgents;

    @Column(name = "emoney_other", precision = 19, scale = 6)
    private BigDecimal emoneyOther;

    @Column(name = "emoney_total", precision = 19, scale = 6)
    private BigDecimal emoneyTotal;

    @Column(name = "trust_total", precision = 19, scale = 6)
    private BigDecimal trustTotal;

    @Column(name = "eligible_total", precision = 19, scale = 6)
    private BigDecimal eligibleTotal;

    @Column(name = "encumbered_total", precision = 19, scale = 6)
    private BigDecimal encumberedTotal;

    @Column(name = "ineligible_total", precision = 19, scale = 6)
    private BigDecimal ineligibleTotal;

    @Column(name = "difference_amount", precision = 19, scale = 6)
    private BigDecimal difference;

    @Column(name = "shortfall", precision = 19, scale = 6)
    private BigDecimal shortfall;

    @Column(name = "coverage_percent", precision = 19, scale = 6)
    private BigDecimal coveragePercent;

    @Column(name = "max_concentration_percent", precision = 19, scale = 6)
    private BigDecimal maxConcentrationPercent;

    @Column(name = "concentration_threshold", precision = 19, scale = 6)
    private BigDecimal concentrationThreshold;

    @Column(name = "concentration_applies", nullable = false)
    private boolean concentrationApplies;
}
