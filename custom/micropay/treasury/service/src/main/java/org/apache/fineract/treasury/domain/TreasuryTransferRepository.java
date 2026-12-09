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

import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TreasuryTransferRepository extends JpaRepository<TreasuryTransfer, Long> {

    @Query("SELECT COUNT(t) FROM TreasuryTransfer t WHERE (t.fromAccountId = :accountId OR t.toAccountId = :accountId) AND t.status IN :statuses")
    long countByAccountAndStatusIn(@Param("accountId") Long accountId, @Param("statuses") Collection<TreasuryTransferStatus> statuses);
}
