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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionBatchRunRepository extends JpaRepository<TransactionBatchRun, Long> {

    Optional<TransactionBatchRun> findByBatchIdAndRunDate(Long batchId, LocalDate runDate);

    @Query("select coalesce(max(r.runNo), 0) from TransactionBatchRun r where r.batchId = :batchId")
    int maxRunNo(@Param("batchId") Long batchId);

    List<TransactionBatchRun> findByBatchIdOrderByRunNoAsc(Long batchId);
}
