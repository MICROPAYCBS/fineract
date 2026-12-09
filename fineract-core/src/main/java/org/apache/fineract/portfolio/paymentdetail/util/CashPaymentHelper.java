/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.paymentdetail.util;

import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;

public final class CashPaymentHelper {

    private CashPaymentHelper() {}

    public static boolean isCashPayment(final PaymentDetail paymentDetail) {
        // No payment detail = system posting (interest, fees, dividends): not cash. Same rule as loans and the till.
        if (paymentDetail == null || paymentDetail.getPaymentType() == null) {
            return false;
        }
        return Boolean.TRUE.equals(paymentDetail.getPaymentType().getIsCashPayment());
    }
}
