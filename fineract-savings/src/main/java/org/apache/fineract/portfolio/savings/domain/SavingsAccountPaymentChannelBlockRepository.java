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

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SavingsAccountPaymentChannelBlockRepository
        extends JpaRepository<SavingsAccountPaymentChannelBlock, Long>, JpaSpecificationExecutor<SavingsAccountPaymentChannelBlock> {

    List<SavingsAccountPaymentChannelBlock> findBySavingsAccount_IdAndUnblockedOnDateIsNull(Long savingsAccountId);

    Optional<SavingsAccountPaymentChannelBlock> findBySavingsAccount_IdAndProductPaymentChannel_IdAndUnblockedOnDateIsNull(
            Long savingsAccountId, Long productPaymentChannelId);

    List<SavingsAccountPaymentChannelBlock> findBySavingsAccount_IdAndProductPaymentChannel_IdAndUnblockedOnDateIsNotNull(
            Long savingsAccountId, Long productPaymentChannelId);
}
