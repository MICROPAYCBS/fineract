/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.service;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.client.domain.ClientAddressRepository;
import org.apache.fineract.portfolio.client.domain.ClientComplianceProfileRepository;
import org.apache.fineract.portfolio.client.domain.ClientContactRepository;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembersRepository;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierRepository;
import org.apache.fineract.portfolio.client.domain.ClientIncomeSourceRepository;
import org.apache.fineract.portfolio.client.domain.ClientOtherBankAccountRepository;
import org.apache.fineract.portfolio.client.exception.ClientCannotBeDeletedHasAssociatedDataException;
import org.apache.fineract.portfolio.client.exception.ClientCannotBeDeletedHasAssociatedDataException.AssociatedDataType;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ClientDeleteAssociatedDataValidator {

    private final ClientFamilyMembersRepository clientFamilyMembersRepository;
    private final ClientAddressRepository clientAddressRepository;
    private final ClientContactRepository clientContactRepository;
    private final ClientIncomeSourceRepository clientIncomeSourceRepository;
    private final ClientComplianceProfileRepository clientComplianceProfileRepository;
    private final ClientOtherBankAccountRepository clientOtherBankAccountRepository;
    private final ClientIdentifierRepository clientIdentifierRepository;

    public void validateNoAssociatedData(final Long clientId) {
        if (this.clientFamilyMembersRepository.existsByClient_Id(clientId)) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.FAMILY_MEMBERS);
        }
        if (this.clientAddressRepository.countByClient_Id(clientId) > 0) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.ADDRESSES);
        }
        if (this.clientContactRepository.existsByClient_Id(clientId)) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.CONTACTS);
        }
        if (this.clientIncomeSourceRepository.existsByClient_Id(clientId)) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.INCOME_SOURCES);
        }
        if (this.clientComplianceProfileRepository.findByClient_Id(clientId).isPresent()) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.COMPLIANCE_PROFILE);
        }
        if (this.clientOtherBankAccountRepository.existsByClient_Id(clientId)) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.OTHER_BANK_ACCOUNTS);
        }
        if (this.clientIdentifierRepository.existsByClient_Id(clientId)) {
            throw new ClientCannotBeDeletedHasAssociatedDataException(clientId, AssociatedDataType.IDENTIFIERS);
        }
    }
}
