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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_currency_legal_tender")
@Getter
@Setter
@NoArgsConstructor
public class CurrencyLegalTender extends AbstractPersistableCustom<Long> {

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(name = "value", nullable = false, scale = 6, precision = 19)
    private BigDecimal value;

    @Column(name = "tender_type", nullable = false)
    private Integer tenderType;

    @Column(name = "label", nullable = false, length = 100)
    private String label;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public LegalTenderType getLegalTenderTypeEnum() {
        return LegalTenderType.fromInt(this.tenderType);
    }

    public void setLegalTenderTypeEnum(final LegalTenderType legalTenderType) {
        this.tenderType = legalTenderType.getId();
    }
}
