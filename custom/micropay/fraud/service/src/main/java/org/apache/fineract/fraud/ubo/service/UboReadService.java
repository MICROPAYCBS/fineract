/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
