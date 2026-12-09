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
import java.util.Optional;
import org.apache.fineract.treasury.liquidity.ConfigStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryRuleSetRepository extends JpaRepository<TreasuryRuleSet, Long> {

    List<TreasuryRuleSet> findAllByOrderByCodeAscVersionAsc();

    List<TreasuryRuleSet> findByCodeOrderByVersionAsc(String code);

    List<TreasuryRuleSet> findByCodeAndStatus(String code, ConfigStatus status);

    Optional<TreasuryRuleSet> findFirstByDefaultSetTrueAndStatus(ConfigStatus status);

    List<TreasuryRuleSet> findByDefaultSetTrue();
}
