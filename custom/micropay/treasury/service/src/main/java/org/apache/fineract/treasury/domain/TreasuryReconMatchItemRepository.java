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
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TreasuryReconMatchItemRepository extends JpaRepository<TreasuryReconMatchItem, Long> {

    List<TreasuryReconMatchItem> findByMatchIdOrderByIdAsc(Long matchId);

    /** Journal entries of the list already tied by an active match. */
    @Query("SELECT i.journalEntryId FROM TreasuryReconMatchItem i, TreasuryReconMatch m WHERE m.id = i.matchId "
            + "AND m.status = org.apache.fineract.treasury.domain.TreasuryReconMatchStatus.ACTIVE AND i.journalEntryId IN :ids")
    List<Long> findActivelyMatchedEntries(@Param("ids") Collection<Long> journalEntryIds);
}
