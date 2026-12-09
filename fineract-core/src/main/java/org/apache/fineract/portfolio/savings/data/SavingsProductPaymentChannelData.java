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

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collection;
import lombok.Builder;
import lombok.Getter;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;

@Getter
@Builder
public final class SavingsProductPaymentChannelData implements Serializable {

    private final Long id;
    private final Long paymentTypeId;
    private final PaymentTypeData paymentType;
    private final boolean isPremium;
    private final boolean isActive;
    private final String name;
    private final String description;
    private final BigDecimal maxDebitPerTxn;
    private final BigDecimal maxDebitPerDay;
    private final BigDecimal maxDebitPerMonth;
    private final Integer maxDebitCountPerDay;
    private final Integer maxDebitCountPerMonth;
    private final BigDecimal maxCreditPerTxn;
    private final BigDecimal maxCreditPerDay;
    private final BigDecimal maxCreditPerMonth;
    private final Integer maxCreditCountPerDay;
    private final Integer maxCreditCountPerMonth;
    private final boolean isAccountTransferChannel;
    private final Collection<SavingsProductPaymentChannelChargeData> charges;

    @Getter
    @Builder
    public static final class SavingsProductPaymentChannelChargeData implements Serializable {

        private final Long id;
        private final Long chargeId;
        private final ChargeData charge;
        private final BigDecimal amount;
    }
}
