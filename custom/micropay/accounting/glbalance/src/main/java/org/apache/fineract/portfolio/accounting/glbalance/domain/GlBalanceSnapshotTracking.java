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
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_gl_balance_snapshot_tracking")
@Getter
@Setter
@NoArgsConstructor
public class GlBalanceSnapshotTracking extends AbstractPersistableCustom<Long> {

    @Column(name = "snapshot_granularity", nullable = false, length = 10)
    private String snapshotGranularity;

    @Column(name = "snapshot_date_from", nullable = false)
    private LocalDate snapshotDateFrom;

    @Column(name = "snapshot_date_to", nullable = false)
    private LocalDate snapshotDateTo;

    @Column(name = "job_execution_id", nullable = false)
    private Long jobExecutionId;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
