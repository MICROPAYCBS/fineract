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
 * Interval during which a product payment channel was inactive. Used so monthly and annual fees that fell due in that
 * interval are not collected after the channel is turned back on. {@code endedOnDate} null means the channel is still
 * inactive.
 */
@Entity
@Table(name = "m_savings_product_payment_channel_hold")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class SavingsProductPaymentChannelHold extends AbstractPersistableCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_payment_channel_id", nullable = false)
    private SavingsProductPaymentChannel productPaymentChannel;

    @Column(name = "started_on_date", nullable = false)
    private LocalDate startedOnDate;

    @Column(name = "ended_on_date")
    private LocalDate endedOnDate;

    public static SavingsProductPaymentChannelHold open(final SavingsProductPaymentChannel productPaymentChannel,
            final LocalDate startedOnDate) {
        return new SavingsProductPaymentChannelHold().setProductPaymentChannel(productPaymentChannel).setStartedOnDate(startedOnDate);
    }
}
