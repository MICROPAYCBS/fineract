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

public interface TreasuryStatementLineRepository extends JpaRepository<TreasuryStatementLine, Long> {

    List<TreasuryStatementLine> findByStatementIdOrderByLineNumberAsc(Long statementId);

    List<TreasuryStatementLine> findByStatementIdAndMatchStatusOrderByLineNumberAsc(Long statementId, TreasuryLineMatchStatus status);

    List<TreasuryStatementLine> findByMatchId(Long matchId);

    @Query("SELECT l.lineKey FROM TreasuryStatementLine l WHERE l.treasuryAccountId = :accountId AND l.lineKey IN :keys")
    List<String> findExistingKeys(@Param("accountId") Long accountId, @Param("keys") Collection<String> keys);

    long countByStatementIdAndMatchStatus(Long statementId, TreasuryLineMatchStatus status);
}
