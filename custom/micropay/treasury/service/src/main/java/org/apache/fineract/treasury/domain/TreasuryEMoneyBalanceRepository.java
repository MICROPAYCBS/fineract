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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.treasury.trust.EMoneyCategory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryEMoneyBalanceRepository extends JpaRepository<TreasuryEMoneyBalance, Long> {

    List<TreasuryEMoneyBalance> findByBalanceDateAndCurrencyCode(LocalDate balanceDate, String currencyCode);

    Optional<TreasuryEMoneyBalance> findByBalanceDateAndCurrencyCodeAndCategory(LocalDate balanceDate, String currencyCode,
            EMoneyCategory category);

    List<TreasuryEMoneyBalance> findByCurrencyCodeAndBalanceDateBetweenOrderByBalanceDateAscCategoryAsc(String currencyCode, LocalDate from,
            LocalDate to);
}
