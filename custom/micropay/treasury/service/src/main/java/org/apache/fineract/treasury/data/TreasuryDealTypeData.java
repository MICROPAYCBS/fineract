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

import org.apache.fineract.treasury.domain.TreasuryDealType;

public record TreasuryDealTypeData(Long id, String code, String name, String instrumentKind, String direction, String interestMethod,
        String defaultDayCount, int defaultFrequency, Long principalGlAccountId, Long interestReceivableGlAccountId,
        Long interestPayableGlAccountId, Long interestIncomeGlAccountId, Long interestExpenseGlAccountId, Long premiumGlAccountId,
        Long discountGlAccountId, Long feeIncomeGlAccountId, Long feeExpenseGlAccountId, boolean active, String feeMethod,
        String amortisationMethod, Long deferredFeeGlAccountId, Long realisedGainGlAccountId, Long realisedLossGlAccountId,
        Long fairValueAdjustmentGlAccountId, Long fairValueGainGlAccountId, Long fairValueLossGlAccountId, Long fairValueReserveGlAccountId,
        Long impairmentExpenseGlAccountId, Long eclAllowanceGlAccountId) {

    public static TreasuryDealTypeData from(final TreasuryDealType type) {
        return new TreasuryDealTypeData(type.getId(), type.getCode(), type.getName(), type.getInstrumentKind().name(),
                type.getDirection().name(), type.getInterestMethod().name(), type.getDefaultDayCount().name(), type.getDefaultFrequency(),
                type.getPrincipalGlAccountId(), type.getInterestReceivableGlAccountId(), type.getInterestPayableGlAccountId(),
                type.getInterestIncomeGlAccountId(), type.getInterestExpenseGlAccountId(), type.getPremiumGlAccountId(),
                type.getDiscountGlAccountId(), type.getFeeIncomeGlAccountId(), type.getFeeExpenseGlAccountId(), type.isActive(),
                type.getFeeMethod().name(), type.getAmortisationMethod().name(), type.getDeferredFeeGlAccountId(),
                type.getRealisedGainGlAccountId(), type.getRealisedLossGlAccountId(), type.getFairValueAdjustmentGlAccountId(),
                type.getFairValueGainGlAccountId(), type.getFairValueLossGlAccountId(), type.getFairValueReserveGlAccountId(),
                type.getImpairmentExpenseGlAccountId(), type.getEclAllowanceGlAccountId());
    }
}
