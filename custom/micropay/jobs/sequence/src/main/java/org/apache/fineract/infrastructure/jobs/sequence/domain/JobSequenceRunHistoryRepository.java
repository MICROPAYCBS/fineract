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

import java.util.List;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Read access to the scheduler run history needed by job sequences. Lives here instead of extending Fineract's
 * {@code ScheduledJobRunHistoryRepository} so the upstream repository stays untouched.
 */
public interface JobSequenceRunHistoryRepository extends JpaRepository<ScheduledJobRunHistory, Long> {

    @Query("select h from ScheduledJobRunHistory h where h.scheduledJobDetail.id = :jobId order by h.version desc")
    List<ScheduledJobRunHistory> findLatestByJobId(@Param("jobId") Long jobId, Pageable pageable);
}
