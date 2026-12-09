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

public interface TransactionBatchItemRepository extends JpaRepository<TransactionBatchItem, Long> {

    List<TransactionBatchItem> findByBatch_IdOrderByIdAsc(Long batchId);

    Optional<TransactionBatchItem> findByIdAndBatch_Id(Long id, Long batchId);

    long countByBatch_Id(Long batchId);

    boolean existsByBatch_IdAndReference(Long batchId, String reference);

    boolean existsByBatch_IdAndReferenceAndIdNot(Long batchId, String reference, Long id);

    void deleteByBatch_Id(Long batchId);
}
