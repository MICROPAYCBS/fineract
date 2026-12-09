/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.paymenttype.domain;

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
 * Interval during which a payment type was inactive system-wide. {@code endedOnDate} null means it is still inactive.
 */
@Entity
@Table(name = "m_payment_type_hold")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class PaymentTypeHold extends AbstractPersistableCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "payment_type_id", nullable = false)
    private PaymentType paymentType;

    @Column(name = "started_on_date", nullable = false)
    private LocalDate startedOnDate;

    @Column(name = "ended_on_date")
    private LocalDate endedOnDate;

    public static PaymentTypeHold open(final PaymentType paymentType, final LocalDate startedOnDate) {
        return new PaymentTypeHold().setPaymentType(paymentType).setStartedOnDate(startedOnDate);
    }
}
