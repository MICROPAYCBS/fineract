/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.address.serialization;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.address.data.FieldConfigurationData;
import org.apache.fineract.portfolio.address.service.FieldConfigurationReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressCommandFromApiJsonDeserializerTest {

    @Mock
    private FieldConfigurationReadPlatformService fieldConfigurationReadPlatformService;

    private AddressCommandFromApiJsonDeserializer deserializer;

    @BeforeEach
    void setUp() {
        this.deserializer = new AddressCommandFromApiJsonDeserializer(new FromJsonHelper(), this.fieldConfigurationReadPlatformService);
        // An address only accepts the fields switched on in its field configuration.
        when(this.fieldConfigurationReadPlatformService.retrieveFieldConfigurationList("ADDRESS"))
                .thenReturn(List.of(enabledField(1L, "postalCode"), enabledField(2L, "addressLine1")));
    }

    private static FieldConfigurationData enabledField(final Long id, final String field) {
        return new FieldConfigurationData(id, "ADDRESS", "CLIENT", field, true, false, "");
    }

    @Test
    void acceptsPostalCodeWithinMaxLength() {
        final String json = """
                {
                  "addressTypeId": 1,
                  "postalCode": "12345-6789"
                }
                """;

        assertThatCode(() -> this.deserializer.validateForCreate(json, true)).doesNotThrowAnyException();
    }

    @Test
    void rejectsPostalCodeExceedingMaxLength() {
        final String json = """
                {
                  "addressTypeId": 1,
                  "postalCode": "VALUE"
                }
                """.replace("VALUE", "A".repeat(21));

        assertThatThrownBy(() -> this.deserializer.validateForCreate(json, true)).isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsAddressLineExceedingMaxLength() {
        final String json = """
                {
                  "addressTypeId": 1,
                  "addressLine1": "VALUE"
                }
                """.replace("VALUE", "A".repeat(101));

        assertThatThrownBy(() -> this.deserializer.validateForCreate(json, true)).isInstanceOf(PlatformApiDataValidationException.class);
    }
}
