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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.junit.jupiter.api.Test;

class CashPaymentHelperTest {

    @Test
    void nullPaymentDetailIsNotCash() {
        assertFalse(CashPaymentHelper.isCashPayment(null));
    }

    @Test
    void paymentDetailWithoutTypeIsNotCash() {
        assertFalse(CashPaymentHelper.isCashPayment(PaymentDetail.instance(null, null, null, null, null, null)));
    }

    @Test
    void nonCashPaymentTypeIsNotCash() {
        final PaymentType paymentType = new PaymentType();
        paymentType.setIsCashPayment(false);
        assertFalse(CashPaymentHelper.isCashPayment(PaymentDetail.instance(paymentType, null, null, null, null, null)));
    }

    @Test
    void cashPaymentTypeIsCash() {
        final PaymentType paymentType = new PaymentType();
        paymentType.setIsCashPayment(true);
        assertTrue(CashPaymentHelper.isCashPayment(PaymentDetail.instance(paymentType, null, null, null, null, null)));
    }
}
