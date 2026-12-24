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
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GlBalanceSnapshotTrackingRepository extends JpaRepository<GlBalanceSnapshotTracking, Long> {

    @Query("SELECT MAX(t.snapshotDateTo) FROM GlBalanceSnapshotTracking t WHERE t.snapshotGranularity = :granularity")
    Optional<LocalDate> findMaxSnapshotDateToByGranularity(@Param("granularity") String granularity);

    @Query("SELECT MAX(t.createdOnUtc) FROM GlBalanceSnapshotTracking t")
    Optional<OffsetDateTime> findLastRunTime();
}
