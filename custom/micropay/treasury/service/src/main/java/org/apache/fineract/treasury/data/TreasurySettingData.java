/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import org.apache.fineract.treasury.domain.TreasurySetting;

public record TreasurySettingData(Long id, String currencyCode, Long cashInTransitGlAccountId, Long floatPaymentTypeId,
        boolean allowInsufficientBalance, boolean reconReferenceRule, boolean reconSameDateRule, boolean reconWindowRule,
        int reconWindowDays, boolean allowLimitReferral, boolean autoSettleCashflows, int rolloverWindowDays, int stalePriceDays) {

    public static TreasurySettingData from(final TreasurySetting setting) {
        return new TreasurySettingData(setting.getId(), setting.getCurrencyCode(), setting.getCashInTransitGlAccountId(),
                setting.getFloatPaymentTypeId(), setting.isAllowInsufficientBalance(), setting.isReconReferenceRule(),
                setting.isReconSameDateRule(), setting.isReconWindowRule(), setting.getReconWindowDays(), setting.isAllowLimitReferral(),
                setting.isAutoSettleCashflows(), setting.getRolloverWindowDays(), setting.getStalePriceDays());
    }
}
