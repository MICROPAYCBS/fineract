/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.paymenttype.service;

/**
 * Runs in the payment-type update transaction after an inactive payment type is turned back on and its hold is closed.
 * Failures propagate to the API caller.
 */
public interface PaymentTypeReactivatedHandler {

    void onPaymentTypeReactivated(Long paymentTypeId);
}
