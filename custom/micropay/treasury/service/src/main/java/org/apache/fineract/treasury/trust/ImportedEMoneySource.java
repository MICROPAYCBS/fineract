/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.trust;

import static org.apache.fineract.treasury.api.TreasuryApiConstants.MODULE_ENABLED_PROPERTY;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.treasury.domain.TreasuryEMoneyBalance;
import org.apache.fineract.treasury.domain.TreasuryEMoneyBalanceRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** E-money balances entered or imported for the date, per category, for wallets kept on another platform. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ImportedEMoneySource implements EMoneySource {

    private final TreasuryEMoneyBalanceRepository repository;

    @Override
    public EMoneySourceType type() {
        return EMoneySourceType.IMPORTED;
    }

    @Override
    public Map<EMoneyCategory, BigDecimal> outstanding(final LocalDate asOf, final String currencyCode) {
        final Map<EMoneyCategory, BigDecimal> outstanding = new EnumMap<>(EMoneyCategory.class);
        for (final TreasuryEMoneyBalance balance : this.repository.findByBalanceDateAndCurrencyCode(asOf, currencyCode)) {
            outstanding.put(balance.getCategory(), balance.getAmount());
        }
        return outstanding;
    }
}
