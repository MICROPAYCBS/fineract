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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.client.data.ClientIdentifierCreateRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierUpdateRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierUpdateResponse;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientIdentifier;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierRepository;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierStatus;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Micropay's client identifier status rules on upstream's typed write service: status is required on create, any case
 * is accepted, a status-only update is allowed, and the active column follows the status.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClientIdentifierWriteServiceImplStatusTest {

    private static final Long CLIENT_ID = 5L;
    private static final Long IDENTIFIER_ID = 9L;

    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private ClientIdentifierRepository clientIdentifierRepository;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;
    @Mock
    private Client client;
    @Mock
    private CodeValue documentType;

    private ClientIdentifierWriteServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ClientIdentifierWriteServiceImpl(clientRepositoryWrapper, clientIdentifierRepository, codeValueRepository);
        when(client.getId()).thenReturn(CLIENT_ID);
        when(clientRepositoryWrapper.findOneWithNotFoundDetection(CLIENT_ID)).thenReturn(client);
        when(documentType.getId()).thenReturn(27L);
        when(documentType.getLabel()).thenReturn("National ID");
        when(codeValueRepository.findOneWithNotFoundDetection(27L)).thenReturn(documentType);
    }

    @Test
    void createRejectsAMissingStatus() {
        assertThrows(PlatformApiDataValidationException.class, () -> service.createClientIdentifier(createRequest(null)));
        assertThrows(PlatformApiDataValidationException.class, () -> service.createClientIdentifier(createRequest(" ")));
        verify(clientIdentifierRepository, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsAnUnknownStatus() {
        assertThrows(PlatformApiDataValidationException.class, () -> service.createClientIdentifier(createRequest("Expired")));
        verify(clientIdentifierRepository, never()).saveAndFlush(any());
    }

    @Test
    void statusOnlyUpdateDeactivatesAndClearsTheActiveFlag() {
        final ClientIdentifier identifier = existing(ClientIdentifierStatus.ACTIVE);

        final ClientIdentifierUpdateResponse response = service.updateClientIdentifier(statusUpdate("Inactive"));

        assertEquals("Inactive", response.getChanges().getStatus());
        assertEquals(ClientIdentifierStatus.INACTIVE.getValue(), identifier.getStatus());
        assertNull(identifier.getActive());
        verify(clientIdentifierRepository).saveAndFlush(identifier);
    }

    @Test
    void sameStatusInAnyCaseIsNotAChange() {
        final ClientIdentifier identifier = existing(ClientIdentifierStatus.ACTIVE);

        final ClientIdentifierUpdateResponse response = service.updateClientIdentifier(statusUpdate("active"));

        assertNull(response.getChanges().getStatus());
        assertEquals(ClientIdentifierStatus.ACTIVE.getValue(), identifier.getActive());
        verify(clientIdentifierRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateRejectsAnUnknownStatus() {
        existing(ClientIdentifierStatus.ACTIVE);

        assertThrows(PlatformApiDataValidationException.class, () -> service.updateClientIdentifier(statusUpdate("Expired")));
    }

    private static ClientIdentifierCreateRequest createRequest(final String status) {
        return ClientIdentifierCreateRequest.builder().clientId(CLIENT_ID).documentTypeId(27L).documentKey("CM123456").status(status)
                .build();
    }

    private static ClientIdentifierUpdateRequest statusUpdate(final String status) {
        return ClientIdentifierUpdateRequest.builder().id(IDENTIFIER_ID).clientId(CLIENT_ID).status(status).build();
    }

    private ClientIdentifier existing(final ClientIdentifierStatus status) {
        final ClientIdentifier identifier = ClientIdentifier.builder().client(client).documentType(documentType).documentKey("CM123456")
                .status(status.getValue()).active(status.isActive() ? status.getValue() : null).build();
        when(clientIdentifierRepository.findById(IDENTIFIER_ID)).thenReturn(Optional.of(identifier));
        return identifier;
    }
}
