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

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobSequenceRepository extends JpaRepository<JobSequence, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    Optional<JobSequence> findByNameIgnoreCase(String name);

    @Query("""
            SELECT DISTINCT s FROM JobSequence s
            LEFT JOIN FETCH s.steps
            WHERE s.id = :id
            """)
    Optional<JobSequence> findByIdWithSteps(@Param("id") Long id);
}
