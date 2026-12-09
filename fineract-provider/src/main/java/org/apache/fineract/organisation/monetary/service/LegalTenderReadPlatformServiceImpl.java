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

import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.data.CurrencyLegalTenderData;
import org.apache.fineract.organisation.teller.domain.CurrencyLegalTender;
import org.apache.fineract.organisation.teller.domain.CurrencyLegalTenderRepository;
import org.apache.fineract.organisation.teller.exception.LegalTenderNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LegalTenderReadPlatformServiceImpl implements LegalTenderReadPlatformService {

    private static final String RESOURCE_NAME = "LEGAL_TENDER";

    private final PlatformSecurityContext context;
    private final CurrencyLegalTenderRepository legalTenderRepository;

    @Override
    @Transactional(readOnly = true)
    public List<CurrencyLegalTenderData> retrieveAll(final String currencyCode, final boolean includeInactive) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME);
        final List<CurrencyLegalTender> tenders = includeInactive
                ? this.legalTenderRepository.findByCurrencyCodeOrderByDisplayOrderAsc(currencyCode)
                : this.legalTenderRepository.findByCurrencyCodeAndIsActiveTrueOrderByDisplayOrderAsc(currencyCode);
        return tenders.stream().map(LegalTenderMapper::toData).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public CurrencyLegalTenderData retrieveOne(final String currencyCode, final Long legalTenderId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME);
        final CurrencyLegalTender legalTender = this.legalTenderRepository.findByIdAndCurrencyCode(legalTenderId, currencyCode)
                .orElseThrow(() -> new LegalTenderNotFoundException(legalTenderId));
        return LegalTenderMapper.toData(legalTender);
    }
}
