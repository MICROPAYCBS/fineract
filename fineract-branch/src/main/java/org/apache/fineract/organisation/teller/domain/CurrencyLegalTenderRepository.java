/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CurrencyLegalTenderRepository extends JpaRepository<CurrencyLegalTender, Long> {

    List<CurrencyLegalTender> findByCurrencyCodeOrderByDisplayOrderAsc(String currencyCode);

    List<CurrencyLegalTender> findByCurrencyCodeAndIsActiveTrueOrderByDisplayOrderAsc(String currencyCode);

    Optional<CurrencyLegalTender> findByIdAndCurrencyCode(Long id, String currencyCode);

    boolean existsByCurrencyCodeAndValueAndTenderTypeAndIdNot(String currencyCode, java.math.BigDecimal value, Integer tenderType, Long id);

    boolean existsByCurrencyCodeAndValueAndTenderType(String currencyCode, java.math.BigDecimal value, Integer tenderType);

    @Query("SELECT CASE WHEN COUNT(line) > 0 THEN TRUE ELSE FALSE END FROM CashLegalTenderLine line WHERE line.legalTender.id = :legalTenderId")
    boolean existsInCashierTransactions(@Param("legalTenderId") Long legalTenderId);
}
