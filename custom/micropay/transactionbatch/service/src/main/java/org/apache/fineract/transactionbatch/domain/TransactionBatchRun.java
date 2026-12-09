/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_txn_batch_run")
public class TransactionBatchRun extends AbstractPersistableCustom<Long> {

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "run_no", nullable = false)
    private Integer runNo;

    @Column(name = "run_date", nullable = false)
    private LocalDate runDate;

    @Column(name = "status", nullable = false)
    private Integer status;

    @Column(name = "posted_count", nullable = false)
    private Integer postedCount;

    @Column(name = "suspended_count", nullable = false)
    private Integer suspendedCount;

    @Column(name = "started_on_utc", nullable = false)
    private OffsetDateTime startedOnUtc;

    @Column(name = "completed_on_utc")
    private OffsetDateTime completedOnUtc;

    @Column(name = "run_by")
    private Long runBy;

    public boolean isCompleted() {
        return TransactionBatchRunStatus.COMPLETED.getValue().equals(this.status);
    }
}
