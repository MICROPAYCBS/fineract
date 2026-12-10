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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.validator.PhoneNumberValidationService;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecksRepository;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MicropayClientDataValidatorTest {

    @Mock
    private ConfigurationReadPlatformService configurationReadPlatformService;
    @Mock
    private EntityDatatableChecksRepository entityDatatableChecksRepository;
    @Mock
    private PhoneNumberValidationService phoneNumberValidationService;

    private ClientDataValidator validator;

    @BeforeEach
    void setUp() {
        when(configurationReadPlatformService.retrieveGlobalConfiguration(anyString()))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(false));
        when(phoneNumberValidationService.getRegex()).thenReturn("^\\+?[0-9]{7,15}$");
        validator = new ClientDataValidator(new FromJsonHelper(), configurationReadPlatformService,
                new MicropayClientIdentifierValidationServiceImpl(null, null, new FromJsonHelper()), entityDatatableChecksRepository,
                phoneNumberValidationService);
    }

    @Test
    void validateForCreate_withContactsArray_doesNotThrowUnsupportedParameter() {
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "contacts": [
                    { "contactTypeId": 1, "contactValue": "+256700000001", "primary": true }
                  ],
                  "clientIdentifiers": [
                    { "documentTypeId": 1, "documentKey": "CM123456", "status": "Active" }
                  ]
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForCreate_withInvalidMobileNumber_throwsPlatformApiDataValidationException() {
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "mobileNo": "phone123",
                  "clientIdentifiers": [
                    { "documentTypeId": 1, "documentKey": "CM123456", "status": "Active" }
                  ]
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.mobileNoParamName.equals(e.getParameterName())));
    }

    @Test
    void validateForCreate_withValidMobileNumber_doesNotThrow() {
        String json = """
                {
                  "officeId": 1,
                  "firstname": "John",
                  "lastname": "Doe",
                  "active": false,
                  "legalFormId": 1,
                  "locale": "en",
                  "dateFormat": "dd MMMM yyyy",
                  "mobileNo": "+919876543210",
                  "clientIdentifiers": [
                    { "documentTypeId": 1, "documentKey": "CM123456", "status": "Active" }
                  ]
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForUpdate_withInvalidMobileNumber_throwsPlatformApiDataValidationException() {
        String json = """
                {
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "mobileNo": "phone123"
                }
                """;

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(json));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.mobileNoParamName.equals(e.getParameterName())));
    }

    @Test
    void validateForUpdate_withValidMobileNumber_doesNotThrow() {
        String json = """
                {
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "mobileNo": "+14155552671"
                }
                """;

        assertDoesNotThrow(() -> validator.validateForUpdate(json));
    }

    @Test
    void validateForUpdate_withOnlyMicropayFields_doesNotThrow() {
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"titleId\": 3}"));
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"subIndustryId\": 7}"));
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"customerClassId\": null}"));
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"emailAddress\": \"a@b.co\"}"));
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"isStaff\": false}"));
    }

    @Test
    void validateForUpdate_withNonPositiveMaritalStatusId_throws() {
        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate("{\"maritalStatusId\": 0}"));

        assertTrue(ex.getErrors().stream().anyMatch(e -> ClientApiConstants.maritalStatusIdParamName.equals(e.getParameterName())));
    }
}
