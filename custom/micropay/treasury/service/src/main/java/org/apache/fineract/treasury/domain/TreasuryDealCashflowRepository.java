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
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TreasuryDealCashflowRepository extends JpaRepository<TreasuryDealCashflow, Long> {

    List<TreasuryDealCashflow> findByDealIdOrderBySequenceNumberAsc(Long dealId);

    @Modifying
    @Query("DELETE FROM TreasuryDealCashflow c WHERE c.dealId = :dealId")
    void deleteByDealId(@Param("dealId") Long dealId);
}
