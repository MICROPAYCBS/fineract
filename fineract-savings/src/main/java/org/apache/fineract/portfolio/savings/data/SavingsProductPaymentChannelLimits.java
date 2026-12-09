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

public record SavingsProductPaymentChannelLimits(SavingsChannelLimitValues debit, SavingsChannelLimitValues credit,
        boolean accountTransferChannel) {

    public SavingsProductPaymentChannelLimits {
        debit = debit == null ? SavingsChannelLimitValues.none() : debit;
        credit = credit == null ? SavingsChannelLimitValues.none() : credit;
    }

    public static SavingsProductPaymentChannelLimits none() {
        return new SavingsProductPaymentChannelLimits(SavingsChannelLimitValues.none(), SavingsChannelLimitValues.none(), false);
    }
}
