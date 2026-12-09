/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScoringScorecardRepository extends JpaRepository<Scorecard, Long> {

    Optional<Scorecard> findFirstByCodeAndStatus(String code, ScorecardStatus status);

    List<Scorecard> findByCodeOrderByVersionDesc(String code);

    List<Scorecard> findAllByOrderByCodeAscVersionDesc();

    boolean existsByCode(String code);

    @Query("SELECT COALESCE(MAX(s.version), 0) FROM ScoringScorecard s WHERE s.code = :code")
    Integer findMaxVersionByCode(@Param("code") String code);
}
