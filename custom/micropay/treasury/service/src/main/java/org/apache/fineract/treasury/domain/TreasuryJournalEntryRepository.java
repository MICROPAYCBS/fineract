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

import java.util.List;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * The journal entries treasury posted: system entries with no entity type, found by their {@code TR-} transaction id.
 */
public interface TreasuryJournalEntryRepository extends JpaRepository<JournalEntry, Long> {

    @Query("select je from JournalEntry je where je.transactionId = :transactionId and je.reversed = false and je.manualEntry = false "
            + "and je.entityType is null order by je.id asc")
    List<JournalEntry> findUnreversedByTransactionId(@Param("transactionId") String transactionId);
}
