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
import org.apache.fineract.treasury.fx.FxRateSource;
import org.apache.fineract.treasury.fx.FxRateStatus;
import org.apache.fineract.treasury.fx.FxRateType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryFxRateRepository extends JpaRepository<TreasuryFxRate, Long> {

    List<TreasuryFxRate> findByBaseCurrencyAndQuoteCurrencyAndStatusOrderByRateDateAscIdAsc(String baseCurrency, String quoteCurrency,
            FxRateStatus status);

    List<TreasuryFxRate> findByBaseCurrencyAndQuoteCurrencyAndRateDateAndRateTypeAndSourceAndStatus(String baseCurrency,
            String quoteCurrency, LocalDate rateDate, FxRateType rateType, FxRateSource source, FxRateStatus status);
}
