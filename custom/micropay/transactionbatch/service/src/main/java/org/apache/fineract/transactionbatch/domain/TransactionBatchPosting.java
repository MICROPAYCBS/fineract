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
@Table(name = "m_txn_batch_posting")
public class TransactionBatchPosting extends AbstractPersistableCustom<Long> {

    @Column(name = "run_id", nullable = false)
    private Long runId;

    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(name = "status", nullable = false)
    private Integer status;

    @Column(name = "error", length = 1000)
    private String error;

    @Column(name = "journal_transaction_id", length = 50)
    private String journalTransactionId;

    @Column(name = "savings_transaction_id")
    private Long savingsTransactionId;

    @Column(name = "suspense_transaction_id", length = 50)
    private String suspenseTransactionId;

    @Column(name = "repair_journal_transaction_id", length = 50)
    private String repairJournalTransactionId;

    @Column(name = "repair_savings_transaction_id")
    private Long repairSavingsTransactionId;

    @Column(name = "repaired_by")
    private Long repairedBy;

    @Column(name = "repaired_on")
    private LocalDate repairedOn;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_on_utc")
    private OffsetDateTime createdOnUtc;

    @Column(name = "last_modified_by")
    private Long lastModifiedBy;

    @Column(name = "last_modified_on_utc")
    private OffsetDateTime lastModifiedOnUtc;

    public boolean isSuspended() {
        return TransactionBatchPostingStatus.SUSPENDED.getValue().equals(this.status);
    }
}
