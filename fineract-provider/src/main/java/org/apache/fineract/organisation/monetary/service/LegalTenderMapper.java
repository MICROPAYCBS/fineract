/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.monetary.service;

import org.apache.fineract.organisation.monetary.data.CurrencyLegalTenderData;
import org.apache.fineract.organisation.teller.domain.CurrencyLegalTender;
import org.apache.fineract.organisation.teller.domain.LegalTenderType;

public final class LegalTenderMapper {

    private LegalTenderMapper() {}

    public static CurrencyLegalTenderData toData(final CurrencyLegalTender entity) {
        return CurrencyLegalTenderData.builder().id(entity.getId()).currencyCode(entity.getCurrencyCode()).value(entity.getValue())
                .tenderType(entity.getLegalTenderTypeEnum().getCode()).label(entity.getLabel()).displayOrder(entity.getDisplayOrder())
                .active(entity.getIsActive()).build();
    }

    public static LegalTenderType parseTenderType(final String tenderTypeCode) {
        return LegalTenderType.fromCode(tenderTypeCode);
    }
}
