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
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavingsAccountPaymentChannelRepository
        extends JpaRepository<SavingsAccountPaymentChannel, Long>, JpaSpecificationExecutor<SavingsAccountPaymentChannel> {

    List<SavingsAccountPaymentChannel> findBySavingsAccountId(Long savingsAccountId);

    List<SavingsAccountPaymentChannel> findBySavingsAccountIdAndStatus(Long savingsAccountId, Integer status);

    Optional<SavingsAccountPaymentChannel> findBySavingsAccountIdAndPaymentTypeIdAndStatus(Long savingsAccountId, Long paymentTypeId,
            Integer status);

    Optional<SavingsAccountPaymentChannel> findFirstBySavingsAccountIdAndPaymentTypeIdAndStatusOrderByIdDesc(Long savingsAccountId,
            Long paymentTypeId, Integer status);

    @Query("select s from SavingsAccountPaymentChannel s where s.productPaymentChannel.id = :channelId and s.status = :status")
    List<SavingsAccountPaymentChannel> findByProductPaymentChannelIdAndStatus(@Param("channelId") Long channelId,
            @Param("status") Integer status);

    @Query("select s from SavingsAccountPaymentChannel s where s.paymentType.id = :paymentTypeId and s.status = :status")
    List<SavingsAccountPaymentChannel> findByPaymentTypeIdAndStatus(@Param("paymentTypeId") Long paymentTypeId,
            @Param("status") Integer status);
}
