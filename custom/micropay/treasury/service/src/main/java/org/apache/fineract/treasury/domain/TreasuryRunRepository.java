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
import org.apache.fineract.treasury.liquidity.RunType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreasuryRunRepository extends JpaRepository<TreasuryRun, Long> {

    List<TreasuryRun> findByRunTypeAndAsOfDateAndCurrencyCode(RunType runType, LocalDate asOfDate, String currencyCode);

    List<TreasuryRun> findByAsOfDateAndCurrencyCode(LocalDate asOfDate, String currencyCode);

    List<TreasuryRun> findBySourceRunId(Long sourceRunId);

    List<TreasuryRun> findByRunTypeAndCurrencyCodeAndAsOfDateBetweenOrderByAsOfDateDescIdDesc(RunType runType, String currencyCode,
            LocalDate from, LocalDate to);
}
