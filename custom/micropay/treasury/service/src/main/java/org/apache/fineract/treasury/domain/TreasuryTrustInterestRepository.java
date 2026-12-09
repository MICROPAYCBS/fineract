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
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryTrustInterestRepository extends JpaRepository<TreasuryTrustInterest, Long> {

    List<TreasuryTrustInterest> findByCurrencyCodeAndInterestDateBetweenOrderByInterestDateAscIdAsc(String currencyCode, LocalDate from,
            LocalDate to);

    void deleteByInterestDateAndCurrencyCode(LocalDate interestDate, String currencyCode);
}
