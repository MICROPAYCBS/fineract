/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SavingsAccountChannelLimitRepository
        extends JpaRepository<SavingsAccountChannelLimit, Long>, JpaSpecificationExecutor<SavingsAccountChannelLimit> {

    Optional<SavingsAccountChannelLimit> findBySavingsAccountIdAndProductPaymentChannelIdAndDirection(Long savingsAccountId,
            Long productPaymentChannelId, SavingsChannelLimitDirection direction);
}
