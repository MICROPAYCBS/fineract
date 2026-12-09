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
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/**
 * Account-level hold on a product payment channel. The premium subscription, when there is one, stays active.
 * {@code unblockedOnDate} null means the hold is still in force.
 */
@Entity
@Table(name = "m_savings_account_payment_channel_block")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class SavingsAccountPaymentChannelBlock extends AbstractPersistableCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "savings_account_id", nullable = false)
    private SavingsAccount savingsAccount;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_payment_channel_id", nullable = false)
    private SavingsProductPaymentChannel productPaymentChannel;

    @Column(name = "blocked_on_date", nullable = false)
    private LocalDate blockedOnDate;

    @Column(name = "unblocked_on_date")
    private LocalDate unblockedOnDate;

    public static SavingsAccountPaymentChannelBlock block(final SavingsAccount savingsAccount,
            final SavingsProductPaymentChannel productPaymentChannel, final LocalDate blockedOnDate) {
        return new SavingsAccountPaymentChannelBlock().setSavingsAccount(savingsAccount).setProductPaymentChannel(productPaymentChannel)
                .setBlockedOnDate(blockedOnDate);
    }

    public boolean isOpen() {
        return this.unblockedOnDate == null;
    }
}
