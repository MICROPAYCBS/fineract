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

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.treasury.limits.LimitStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TreasuryLimitRepository extends JpaRepository<TreasuryLimit, Long> {

    Optional<TreasuryLimit> findByCode(String code);

    List<TreasuryLimit> findByStatusOrderByCodeAsc(LimitStatus status);

    List<TreasuryLimit> findAllByOrderByCodeAsc();

    /** The limit locked for update, so that evaluations of it record their breaches one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM TreasuryLimit l WHERE l.id = :id")
    Optional<TreasuryLimit> lockById(@Param("id") Long id);
}
