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

import java.time.OffsetDateTime;
import java.util.List;

/** The tenant's treasury settings: each in effect, as set for the tenant (null: not set) and the deployment default. */
public record TreasuryTenantSettingData(String baseCurrency, String baseCurrencyTenant, String baseCurrencyDefault, int fxMaxRateAgeDays,
        Integer fxMaxRateAgeDaysTenant, int fxMaxRateAgeDaysDefault, String nopCapitalBasis, String nopCapitalBasisTenant,
        String nopCapitalBasisDefault, Long lastModifiedBy, OffsetDateTime lastModifiedOnUtc, String clientType, String emoneySource,
        List<Long> emoneyCustomerProductIds, List<Long> emoneyAgentProductIds, List<Long> emoneyOtherProductIds,
        Long trustInterestGlAccountId) {
}
