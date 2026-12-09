/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_savings_account_channel_limit_consumption")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class SavingsAccountChannelLimitConsumption extends AbstractPersistableCustom<Long> {

    @Column(name = "savings_account_transaction_id", nullable = false)
    private Long savingsAccountTransactionId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "usage_id", nullable = false)
    private SavingsAccountChannelLimitUsage usage;

    @Column(name = "amount", nullable = false, scale = 6, precision = 19)
    private BigDecimal amount;

    @Column(name = "txn_count", nullable = false)
    private Integer transactionCount;

    public static SavingsAccountChannelLimitConsumption of(final Long savingsAccountTransactionId,
            final SavingsAccountChannelLimitUsage usage, final BigDecimal amount, final int transactionCount) {
        return new SavingsAccountChannelLimitConsumption().setSavingsAccountTransactionId(savingsAccountTransactionId).setUsage(usage)
                .setAmount(amount).setTransactionCount(transactionCount);
    }
}
