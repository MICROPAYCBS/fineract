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
import org.apache.fineract.treasury.deal.DealStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryDealRepository extends JpaRepository<TreasuryDeal, Long> {

    List<TreasuryDeal> findByCounterpartyIdAndStatusIn(Long counterpartyId, Collection<DealStatus> statuses);

    long countByCounterpartyIdAndStatusIn(Long counterpartyId, Collection<DealStatus> statuses);

    long countByDealTypeIdAndStatusIn(Long dealTypeId, Collection<DealStatus> statuses);

    long countBySettlementAccountIdAndStatusIn(Long settlementAccountId, Collection<DealStatus> statuses);

    List<TreasuryDeal> findByStatusOrderByIdAsc(DealStatus status);

    List<TreasuryDeal> findByStatusAndCurrencyCodeOrderByIdAsc(DealStatus status, String currencyCode);
}
