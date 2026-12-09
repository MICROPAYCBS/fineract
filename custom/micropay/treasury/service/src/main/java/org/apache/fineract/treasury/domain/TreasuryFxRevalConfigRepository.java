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
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface TreasuryFxRevalConfigRepository extends JpaRepository<TreasuryFxRevalConfig, Long> {

    Optional<TreasuryFxRevalConfig> findByGlAccountIdAndCurrencyCode(Long glAccountId, String currencyCode);

    List<TreasuryFxRevalConfig> findAllByOrderByCurrencyCodeAscGlAccountIdAsc();

    /** The configs locked for update: a revaluation reads what was posted and posts the difference, one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<TreasuryFxRevalConfig> findByActiveTrueOrderByCurrencyCodeAscGlAccountIdAsc();
}
