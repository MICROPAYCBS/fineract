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
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryPriceRepository extends JpaRepository<TreasuryPrice, Long> {

    Optional<TreasuryPrice> findByInstrumentIdAndPriceDate(String instrumentId, LocalDate priceDate);

    /** The latest price on or before the date. */
    Optional<TreasuryPrice> findFirstByInstrumentIdAndPriceDateLessThanEqualOrderByPriceDateDesc(String instrumentId, LocalDate date);

    List<TreasuryPrice> findByInstrumentIdAndPriceDateBetweenOrderByPriceDateAsc(String instrumentId, LocalDate from, LocalDate to);
}
