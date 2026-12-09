/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.service;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReactivatedHandler;
import org.springframework.stereotype.Component;

/**
 * Rolls savings channel fees forward when a payment type is turned back on, in the same transaction as the hold close.
 */
@Component
@RequiredArgsConstructor
public class PaymentTypeReactivatedListener implements PaymentTypeReactivatedHandler {

    private final SavingsPaymentChannelFeeHoldService feeHoldService;

    @Override
    public void onPaymentTypeReactivated(final Long paymentTypeId) {
        this.feeHoldService.skipMissedCyclesForPaymentType(paymentTypeId);
    }
}
