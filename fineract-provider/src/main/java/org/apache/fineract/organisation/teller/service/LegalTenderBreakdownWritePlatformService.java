/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderLine;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderLineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LegalTenderBreakdownWritePlatformService {

    private final CashLegalTenderLineRepository cashLegalTenderLineRepository;

    @Transactional
    public void saveLines(final List<CashLegalTenderLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        this.cashLegalTenderLineRepository.saveAll(lines);
    }
}
