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
import org.apache.fineract.treasury.liquidity.ConfigStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryAssumptionSetRepository extends JpaRepository<TreasuryAssumptionSet, Long> {

    List<TreasuryAssumptionSet> findAllByOrderByCodeAscVersionAsc();

    List<TreasuryAssumptionSet> findByCodeOrderByVersionAsc(String code);

    List<TreasuryAssumptionSet> findByCodeAndStatus(String code, ConfigStatus status);

    /** Active sets, the most recently activated first. */
    List<TreasuryAssumptionSet> findByStatusOrderByActivatedOnDateDescIdDesc(ConfigStatus status);
}
