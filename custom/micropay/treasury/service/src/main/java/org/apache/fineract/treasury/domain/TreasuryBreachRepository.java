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

import java.util.Collection;
import java.util.List;
import org.apache.fineract.treasury.limits.BreachStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryBreachRepository extends JpaRepository<TreasuryBreach, Long> {

    List<TreasuryBreach> findByLimitIdAndStatusIn(Long limitId, Collection<BreachStatus> statuses);
}
