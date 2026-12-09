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

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavingsAccountChannelLimitUsageRepository
        extends JpaRepository<SavingsAccountChannelLimitUsage, Long>, JpaSpecificationExecutor<SavingsAccountChannelLimitUsage> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u from SavingsAccountChannelLimitUsage u
            where u.savingsAccount.id = :accountId
              and u.productPaymentChannel.id = :channelId
              and u.direction = :direction
              and u.periodType = :periodType
              and u.periodStart = :periodStart
            """)
    Optional<SavingsAccountChannelLimitUsage> findForUpdate(@Param("accountId") Long accountId, @Param("channelId") Long channelId,
            @Param("direction") SavingsChannelLimitDirection direction, @Param("periodType") SavingsChannelLimitPeriodType periodType,
            @Param("periodStart") LocalDate periodStart);

    Optional<SavingsAccountChannelLimitUsage> findBySavingsAccountIdAndProductPaymentChannelIdAndDirectionAndPeriodTypeAndPeriodStart(
            Long savingsAccountId, Long productPaymentChannelId, SavingsChannelLimitDirection direction,
            SavingsChannelLimitPeriodType periodType, LocalDate periodStart);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from SavingsAccountChannelLimitUsage u where u.id = :id")
    Optional<SavingsAccountChannelLimitUsage> findOneForUpdate(@Param("id") Long id);
}
