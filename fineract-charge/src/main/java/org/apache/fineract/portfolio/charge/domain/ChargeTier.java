/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.charge.domain;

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
import org.apache.fineract.portfolio.charge.data.ChargeTierData;

@Entity
@Table(name = "m_charge_tier")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class ChargeTier extends AbstractPersistableCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "charge_id", nullable = false)
    private Charge charge;

    @Column(name = "amount_range_from", scale = 6, precision = 19, nullable = false)
    private BigDecimal amountRangeFrom;

    @Column(name = "amount_range_to", scale = 6, precision = 19)
    private BigDecimal amountRangeTo;

    @Column(name = "amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal amount;

    public static ChargeTier create(final Charge charge, final BigDecimal amountRangeFrom, final BigDecimal amountRangeTo,
            final BigDecimal amount) {
        return new ChargeTier().setCharge(charge).setAmountRangeFrom(amountRangeFrom).setAmountRangeTo(amountRangeTo).setAmount(amount);
    }

    public boolean matches(final BigDecimal baseAmount) {
        if (baseAmount == null || amountRangeFrom == null) {
            return false;
        }
        final boolean fromInclusive = baseAmount.compareTo(amountRangeFrom) >= 0;
        final boolean toExclusive = amountRangeTo == null || baseAmount.compareTo(amountRangeTo) < 0;
        return fromInclusive && toExclusive;
    }

    public ChargeTierData toData() {
        return ChargeTierData.builder().id(getId()).amountRangeFrom(amountRangeFrom).amountRangeTo(amountRangeTo).amount(amount).build();
    }
}
