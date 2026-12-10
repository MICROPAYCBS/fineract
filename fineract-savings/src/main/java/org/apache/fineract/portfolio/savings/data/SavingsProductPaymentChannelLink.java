/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;

/**
 * Parsed product payment-channel catalog entry before persistence.
 */
public record SavingsProductPaymentChannelLink(PaymentType paymentType, boolean premium, boolean active, String name, String description,
        List<ChannelChargeLink> charges, SavingsProductPaymentChannelLimits limits) {

    public record ChannelChargeLink(Charge charge, BigDecimal amount) {
    }

    @Override
    public List<ChannelChargeLink> charges() {
        return charges == null ? Collections.emptyList() : charges;
    }

    @Override
    public SavingsProductPaymentChannelLimits limits() {
        return limits == null ? SavingsProductPaymentChannelLimits.none() : limits;
    }

    public static List<ChannelChargeLink> mutableCharges() {
        return new ArrayList<>();
    }
}
