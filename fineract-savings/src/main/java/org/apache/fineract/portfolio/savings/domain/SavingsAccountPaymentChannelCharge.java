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

import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_savings_account_payment_channel_charge", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "account_payment_channel_id", "savings_account_charge_id" }, name = "uk_sap_channel_charge") })
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class SavingsAccountPaymentChannelCharge extends AbstractPersistableCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "account_payment_channel_id", nullable = false)
    private SavingsAccountPaymentChannel accountPaymentChannel;

    @ManyToOne(optional = false)
    @JoinColumn(name = "savings_account_charge_id", nullable = false)
    private SavingsAccountCharge savingsAccountCharge;

    public static SavingsAccountPaymentChannelCharge create(final SavingsAccountPaymentChannel subscription,
            final SavingsAccountCharge savingsAccountCharge) {
        return new SavingsAccountPaymentChannelCharge().setAccountPaymentChannel(subscription)
                .setSavingsAccountCharge(savingsAccountCharge);
    }
}
