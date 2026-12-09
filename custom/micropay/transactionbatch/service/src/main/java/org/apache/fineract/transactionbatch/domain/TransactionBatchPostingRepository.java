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

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionBatchPostingRepository extends JpaRepository<TransactionBatchPosting, Long> {

    Optional<TransactionBatchPosting> findByRunIdAndItemId(Long runId, Long itemId);

    List<TransactionBatchPosting> findByRunId(Long runId);

    Optional<TransactionBatchPosting> findByIdAndItemId(Long id, Long itemId);

    @Query("select p from TransactionBatchPosting p where p.itemId = :itemId and p.status = :status order by p.id asc")
    List<TransactionBatchPosting> findByItemAndStatus(@Param("itemId") Long itemId, @Param("status") Integer status);

    @Query("""
            select count(p) from TransactionBatchPosting p
            where p.status = :suspended
            and p.itemId in (select i.id from TransactionBatchItem i where i.batch.id = :batchId)
            """)
    long countUnrepaired(@Param("batchId") Long batchId, @Param("suspended") Integer suspended);

    @Query("""
            select count(p) from TransactionBatchPosting p
            where p.itemId = :itemId and p.status = :suspended
            """)
    long countSuspendedForItem(@Param("itemId") Long itemId, @Param("suspended") Integer suspended);

    @Query("select p.itemId from TransactionBatchPosting p where p.runId = :runId")
    List<Long> findItemIdsByRunId(@Param("runId") Long runId);
}
