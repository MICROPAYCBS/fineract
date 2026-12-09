/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InterBranchGlRuleRepository extends JpaRepository<InterBranchGlRule, Long> {

    @Query("""
            SELECT CASE WHEN COUNT(r) > 0 THEN TRUE ELSE FALSE END FROM InterBranchGlRule r
            WHERE r.leftOffice IS NULL AND r.rightOffice IS NULL AND r.id <> :excludeId
            """)
    boolean existsDefaultRuleExcludingId(@Param("excludeId") Long excludeId);

    @Query("""
            SELECT CASE WHEN COUNT(r) > 0 THEN TRUE ELSE FALSE END FROM InterBranchGlRule r
            WHERE r.leftOffice IS NULL AND r.rightOffice IS NULL
            """)
    boolean existsDefaultRule();

    @Query("""
            SELECT r FROM InterBranchGlRule r WHERE r.status = 'ACTIVE'
            AND (r.currencyCode IS NULL OR r.currencyCode = :currencyCode)
            AND (
              (r.leftOffice.id = :servicingOfficeId AND r.rightOffice.id = :homeOfficeId)
              OR (r.leftOffice.id = :homeOfficeId AND r.rightOffice.id = :servicingOfficeId)
              OR (r.leftOffice IS NULL AND r.rightOffice IS NULL)
            )
            ORDER BY CASE WHEN r.leftOffice IS NULL THEN 1 ELSE 0 END
            """)
    List<InterBranchGlRule> findActiveRulesForOffices(@Param("servicingOfficeId") Long servicingOfficeId,
            @Param("homeOfficeId") Long homeOfficeId, @Param("currencyCode") String currencyCode);
}
