/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.domain;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GlBalanceSnapshotRepository extends JpaRepository<GlBalanceSnapshot, GlBalanceSnapshotId> {

    @Query("SELECT MAX(s.id.snapshotDate) FROM GlBalanceSnapshot s WHERE s.id.snapshotGranularity = :granularity")
    Optional<LocalDate> findMaxSnapshotDateByGranularity(@Param("granularity") String granularity);

    @Modifying
    @Query("DELETE FROM GlBalanceSnapshot s WHERE s.id.snapshotDate = :snapshotDate AND s.id.snapshotGranularity = :granularity")
    void deleteBySnapshotDateAndGranularity(@Param("snapshotDate") LocalDate snapshotDate, @Param("granularity") String granularity);
}
