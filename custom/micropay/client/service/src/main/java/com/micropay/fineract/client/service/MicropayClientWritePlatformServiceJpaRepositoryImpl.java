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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.service;

import com.micropay.fineract.client.industry.service.ProhibitedIndustryRule;
import lombok.AllArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.exception.ClientMustBeDraftToBeSubmittedException;
import org.apache.fineract.portfolio.client.exception.ClientMustBePendingToBeActivatedException;
import org.apache.fineract.portfolio.client.service.ClientAssignmentWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientContactValidationService;
import org.apache.fineract.portfolio.client.service.ClientIdentifierValidationService;
import org.apache.fineract.portfolio.client.service.ClientLifecycleWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientWritePlatformService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Micropay's client write service, in place of upstream's ClientWritePlatformServiceJpaRepositoryImpl (the same facade
 * over upstream's split client services).
 * <p>
 * Create, update and delete go to {@link MicropayClientCreateUpdateWriteService}, Micropay's copy of upstream's
 * ClientCreateUpdateWritePlatformService. Activation runs Micropay's checks (the client is pending, its customer class
 * is ready, mandatory contacts and a person's identifier are present, a prohibited industry is approved) before
 * upstream's activation. Submit (draft to pending) is Micropay's own. Everything else is upstream's.
 */
@AllArgsConstructor
@Service
public class MicropayClientWritePlatformServiceJpaRepositoryImpl implements ClientWritePlatformService {

    private final PlatformSecurityContext context;
    private final ClientRepositoryWrapper clientRepository;
    private final MicropayClientCreateUpdateWriteService clientCreateUpdateWriteService;
    private final ClientLifecycleWritePlatformService clientLifecycleWritePlatformService;
    private final ClientAssignmentWritePlatformService clientAssignmentWritePlatformService;
    private final ClientContactValidationService clientContactValidationService;
    private final ClientIdentifierValidationService clientIdentifierValidationService;
    private final ProhibitedIndustryRule prohibitedIndustryRule;

    @Override
    public CommandProcessingResult deleteClient(final Long clientId) {
        return this.clientCreateUpdateWriteService.deleteClient(clientId);
    }

    @Override
    public CommandProcessingResult createClient(final JsonCommand command) {
        return this.clientCreateUpdateWriteService.createClient(command);
    }

    @Override
    public CommandProcessingResult updateClient(final Long clientId, final JsonCommand command) {
        return this.clientCreateUpdateWriteService.updateClient(clientId, command);
    }

    @Transactional
    @Override
    public CommandProcessingResult activateClient(final Long clientId, final JsonCommand command) {
        final Client client = this.clientRepository.findOneWithNotFoundDetection(clientId);
        if (client.isNotPending()) {
            throw new ClientMustBePendingToBeActivatedException(clientId);
        }
        if (client.getCustomerClassId() != null) {
            this.clientCreateUpdateWriteService.validateCustomerClassReadinessForActivation(client);
        }
        this.clientContactValidationService.validateMandatoryContactsForClient(clientId);
        this.clientIdentifierValidationService.validateAtLeastOneIdentifierForPersonClient(clientId, client.getLegalForm());
        this.prohibitedIndustryRule.requireAllowed(clientId, client.getSubIndustryId());
        return this.clientLifecycleWritePlatformService.activateClient(clientId, command);
    }

    @Transactional
    @Override
    public CommandProcessingResult submitClient(final Long clientId, final JsonCommand command) {
        this.context.authenticatedUser();

        final Client client = this.clientRepository.findOneWithNotFoundDetection(clientId);
        if (client.isNotDraft()) {
            throw new ClientMustBeDraftToBeSubmittedException(clientId);
        }
        client.submit();
        this.clientRepository.saveAndFlush(client);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withOfficeId(client.officeId()) //
                .withEntityExternalId(client.getExternalId()) //
                .withClientId(clientId) //
                .withEntityId(clientId) //
                .build();
    }

    @Override
    public CommandProcessingResult unassignClientStaff(final Long clientId, final JsonCommand command) {
        return this.clientAssignmentWritePlatformService.unassignClientStaff(clientId, command);
    }

    @Override
    public CommandProcessingResult assignClientStaff(final Long clientId, final JsonCommand command) {
        return this.clientAssignmentWritePlatformService.assignClientStaff(clientId, command);
    }

    @Override
    public CommandProcessingResult closeClient(final Long clientId, final JsonCommand command) {
        return this.clientLifecycleWritePlatformService.closeClient(clientId, command);
    }

    @Override
    public CommandProcessingResult updateDefaultSavingsAccount(final Long clientId, final JsonCommand command) {
        return this.clientAssignmentWritePlatformService.updateDefaultSavingsAccount(clientId, command);
    }

    @Override
    public CommandProcessingResult rejectClient(final Long entityId, final JsonCommand command) {
        return this.clientLifecycleWritePlatformService.rejectClient(entityId, command);
    }

    @Override
    public CommandProcessingResult withdrawClient(final Long entityId, final JsonCommand command) {
        return this.clientLifecycleWritePlatformService.withdrawClient(entityId, command);
    }

    @Override
    public CommandProcessingResult reActivateClient(final Long entityId, final JsonCommand command) {
        return this.clientLifecycleWritePlatformService.reActivateClient(entityId, command);
    }

    @Override
    public CommandProcessingResult undoRejection(final Long entityId, final JsonCommand command) {
        return this.clientLifecycleWritePlatformService.undoRejection(entityId, command);
    }

    @Override
    public CommandProcessingResult undoWithdrawal(final Long entityId, final JsonCommand command) {
        return this.clientLifecycleWritePlatformService.undoWithdrawal(entityId, command);
    }
}
