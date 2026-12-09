/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierRepository;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierStatus;
import org.apache.fineract.portfolio.client.domain.IdentityTypeRepository;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MicropayClientIdentifierValidationServiceImplTest {

    @Mock
    private IdentityTypeRepository identityTypeRepository;

    @Mock
    private ClientIdentifierRepository clientIdentifierRepository;

    private MicropayClientIdentifierValidationServiceImpl validationService;

    @BeforeEach
    void setUp() {
        validationService = new MicropayClientIdentifierValidationServiceImpl(identityTypeRepository, clientIdentifierRepository,
                new FromJsonHelper());
    }

    @Test
    void validateAtLeastOneIdentifierForPersonCreate_withValidIdentifier_doesNotThrow() {
        final String json = """
                {
                  "legalFormId": 1,
                  "clientIdentifiers": [
                    { "documentTypeId": 1, "documentKey": "CM123456", "status": "Active" }
                  ]
                }
                """;

        assertDoesNotThrow(() -> validationService.validateAtLeastOneIdentifierForPersonCreate(new FromJsonHelper().parse(json),
                LegalForm.PERSON.getValue()));
    }

    @Test
    void validateAtLeastOneIdentifierForPersonCreate_withoutIdentifiers_throws() {
        final String json = """
                {
                  "legalFormId": 1
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class, () -> validationService
                .validateAtLeastOneIdentifierForPersonCreate(new FromJsonHelper().parse(json), LegalForm.PERSON.getValue()));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.clientIdentifiers.equals(e.getParameterName())));
    }

    @Test
    void validateAtLeastOneIdentifierForPersonCreate_forEntity_doesNotThrowWithoutIdentifiers() {
        final String json = """
                {
                  "legalFormId": 2
                }
                """;

        assertDoesNotThrow(() -> validationService.validateAtLeastOneIdentifierForPersonCreate(new FromJsonHelper().parse(json),
                LegalForm.ENTITY.getValue()));
    }

    @Test
    void validateAtLeastOneIdentifierForPersonClient_withoutIdentifiers_throws() {
        when(clientIdentifierRepository.countByClient_IdAndStatus(1L, ClientIdentifierStatus.ACTIVE.getValue())).thenReturn(0L);

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validationService.validateAtLeastOneIdentifierForPersonClient(1L, LegalForm.PERSON.getValue()));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.clientIdentifiers.equals(e.getParameterName())));
    }

    @Test
    void validateAtLeastOneIdentifierForPersonClient_withIdentifier_doesNotThrow() {
        when(clientIdentifierRepository.countByClient_IdAndStatus(1L, ClientIdentifierStatus.ACTIVE.getValue())).thenReturn(1L);

        assertDoesNotThrow(() -> validationService.validateAtLeastOneIdentifierForPersonClient(1L, LegalForm.PERSON.getValue()));
    }
}
