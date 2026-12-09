/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobSequenceRunRepository extends JpaRepository<JobSequenceRun, Long> {

    boolean existsBySequenceIdAndStatus(Long sequenceId, JobSequenceRunStatus status);

    List<JobSequenceRun> findBySequenceIdOrderByStartedAtDesc(Long sequenceId);

    @Query("""
            SELECT DISTINCT r FROM JobSequenceRun r
            LEFT JOIN FETCH r.steps
            WHERE r.id = :id
            """)
    Optional<JobSequenceRun> findByIdWithSteps(@Param("id") Long id);

    List<JobSequenceRun> findBySequenceIdAndStatus(Long sequenceId, JobSequenceRunStatus status);

    @Modifying
    @Query("UPDATE JobSequenceRun r SET r.lastHeartbeatAt = :now WHERE r.id = :id")
    int touchHeartbeat(@Param("id") Long id, @Param("now") OffsetDateTime now);
}
