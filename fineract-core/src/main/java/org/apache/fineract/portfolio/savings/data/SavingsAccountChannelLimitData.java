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
import java.time.OffsetDateTime;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public final class SavingsAccountChannelLimitData implements Serializable {

    private final Long id;
    private final Long savingsAccountId;
    private final Long productPaymentChannelId;
    private final Long paymentTypeId;
    private final String direction;
    private final BigDecimal ceilingPerTxn;
    private final BigDecimal ceilingPerDay;
    private final BigDecimal ceilingPerMonth;
    private final Integer ceilingCountPerDay;
    private final Integer ceilingCountPerMonth;
    private final BigDecimal maxPerTxn;
    private final BigDecimal maxPerDay;
    private final BigDecimal maxPerMonth;
    private final Integer maxCountPerDay;
    private final Integer maxCountPerMonth;
    private final BigDecimal pendingMaxPerTxn;
    private final BigDecimal pendingMaxPerDay;
    private final BigDecimal pendingMaxPerMonth;
    private final Integer pendingMaxCountPerDay;
    private final Integer pendingMaxCountPerMonth;
    private final OffsetDateTime pendingEffectiveOn;
    private final BigDecimal effectivePerTxn;
    private final BigDecimal effectivePerDay;
    private final BigDecimal effectivePerMonth;
    private final Integer effectiveCountPerDay;
    private final Integer effectiveCountPerMonth;
    private final BigDecimal usedToday;
    private final Integer countToday;
    private final BigDecimal usedThisMonth;
    private final Integer countThisMonth;
    private final BigDecimal remainingToday;
    private final BigDecimal remainingThisMonth;
    private final Integer remainingCountToday;
    private final Integer remainingCountThisMonth;
}
