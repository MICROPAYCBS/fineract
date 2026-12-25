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

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionBatchRepository extends JpaRepository<TransactionBatch, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from TransactionBatch b where b.id = :id")
    Optional<TransactionBatch> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select b.id from TransactionBatch b
            where b.status = :active
            and ((b.recurring = false and (b.effectiveDate is null or b.effectiveDate <= :businessDate))
              or (b.recurring = true and b.nextPostingDate is not null and b.nextPostingDate <= :businessDate))
            order by b.id
            """)
    List<Long> findDueIds(@Param("active") Integer active, @Param("businessDate") LocalDate businessDate);

    @Modifying
    @Query("update TransactionBatch b set b.copiedFromBatchId = null where b.copiedFromBatchId = :id")
    void forgetCopiedFrom(@Param("id") Long id);
}
