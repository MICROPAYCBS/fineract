/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountNumberSequenceRepository extends JpaRepository<AccountNumberSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM AccountNumberSequence s WHERE s.scopeKey = :scopeKey")
    Optional<AccountNumberSequence> findByScopeKeyForUpdate(@Param("scopeKey") String scopeKey);

    @Query("SELECT s FROM AccountNumberSequence s WHERE s.scopeKey = :scopeKey")
    Optional<AccountNumberSequence> findByScopeKey(@Param("scopeKey") String scopeKey);
}
