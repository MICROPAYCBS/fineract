/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ubo.service;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.fraud.ubo.data.UboData;
import org.apache.fineract.fraud.ubo.data.UboSummaryData;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class UboReadService {

    private final UboRepository repository;
    private final BigDecimal significantOwnershipThreshold;

    public UboReadService(UboRepository repository,
            @Value("${" + UboConstants.SIGNIFICANT_OWNERSHIP_PROPERTY + ":25}") BigDecimal significantOwnershipThreshold) {
        this.repository = repository;
        this.significantOwnershipThreshold = significantOwnershipThreshold;
    }

    public UboSummaryData retrieve(Long clientId) {
        final int legalForm = repository.findClientLegalForm(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));
        final List<UboData> owners = repository.findByClient(clientId);
        final BigDecimal total = owners.stream().filter(UboData::isActive).map(UboData::ownershipPercentage).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        final boolean significant = owners.stream().filter(UboData::isActive)
                .anyMatch(o -> o.ownershipPercentage().compareTo(significantOwnershipThreshold) >= 0);
        return new UboSummaryData(clientId, legalForm == UboWriteService.LEGAL_FORM_ENTITY, total, significantOwnershipThreshold,
                significant, owners);
    }
}
