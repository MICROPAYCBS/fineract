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
import java.time.LocalDate;
import java.util.Collection;
import lombok.Builder;
import lombok.Getter;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;

@Getter
@Builder
public final class SavingsAccountPaymentChannelData implements Serializable {

    private final Long id;
    private final Long productPaymentChannelId;
    private final Long paymentTypeId;
    private final PaymentTypeData paymentType;
    private final boolean isPremium;
    private final boolean isActive;
    private final String name;
    private final String description;
    private final EnumOptionData subscriptionStatus;
    private final LocalDate subscribedOnDate;
    private final LocalDate unsubscribedOnDate;
    private final boolean allowedForDeposit;
    private final boolean blocked;
    private final LocalDate blockedOnDate;
    private final Collection<SavingsProductPaymentChannelData.SavingsProductPaymentChannelChargeData> charges;
}
