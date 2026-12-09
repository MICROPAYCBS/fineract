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
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.portfolio.charge.domain.Charge;

@Entity
@Table(name = "m_savings_product_payment_channel_charge", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "product_payment_channel_id", "charge_id" }, name = "uk_spp_channel_charge") })
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class SavingsProductPaymentChannelCharge extends AbstractPersistableCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_payment_channel_id", nullable = false)
    private SavingsProductPaymentChannel productPaymentChannel;

    @ManyToOne(optional = false)
    @JoinColumn(name = "charge_id", nullable = false)
    private Charge charge;

    @Column(name = "amount", scale = 6, precision = 19)
    private BigDecimal amount;

    public static SavingsProductPaymentChannelCharge create(final SavingsProductPaymentChannel channel, final Charge charge,
            final BigDecimal amount) {
        return new SavingsProductPaymentChannelCharge().setProductPaymentChannel(channel).setCharge(charge).setAmount(amount);
    }
}
