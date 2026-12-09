/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_cash_legal_tender_line")
@Getter
@Setter
@NoArgsConstructor
public class CashLegalTenderLine extends AbstractPersistableCustom<Long> {

    @Column(name = "source_type", nullable = false)
    private Integer sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "legal_tender_id", nullable = false)
    private CurrencyLegalTender legalTender;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "line_amount", nullable = false, scale = 6, precision = 19)
    private BigDecimal lineAmount;

    public CashLegalTenderSourceType getSourceTypeEnum() {
        return CashLegalTenderSourceType.fromInt(this.sourceType);
    }

    public void setSourceTypeEnum(final CashLegalTenderSourceType sourceType) {
        this.sourceType = sourceType.getId();
    }

    public static CashLegalTenderLine createNew(final CashLegalTenderSourceType sourceType, final Long sourceId,
            final CurrencyLegalTender legalTender, final Integer quantity, final BigDecimal lineAmount) {
        final CashLegalTenderLine line = new CashLegalTenderLine();
        line.setSourceTypeEnum(sourceType);
        line.setSourceId(sourceId);
        line.setLegalTender(legalTender);
        line.setQuantity(quantity);
        line.setLineAmount(lineAmount);
        return line;
    }
}
