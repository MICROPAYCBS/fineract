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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UboWriteServiceTest {

    private static final Long CLIENT_ID = 3L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private UboRepository repository;

    private UboWriteService underTest;

    @BeforeEach
    void setUp() {
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(1L);
        when(context.authenticatedUser()).thenReturn(user);
        underTest = new UboWriteService(context, new FromJsonHelper(), repository);
    }

    @Test
    void ownersMayTogetherHoldUpToOneHundredPercent() {
        when(repository.findClientLegalForm(CLIENT_ID)).thenReturn(Optional.of(UboWriteService.LEGAL_FORM_ENTITY));
        when(repository.totalActiveOwnership(CLIENT_ID, null)).thenReturn(new BigDecimal("60.00"));
        when(repository.insert(any(), eq(CLIENT_ID), eq(1L), any())).thenReturn(9L);

        assertEquals(9L, underTest.create(CLIENT_ID, command("{\"uboName\": \"A. Owner\", \"ownershipPercentage\": 40}")).getResourceId());
    }

    @Test
    void ownersCannotTogetherHoldMoreThanOneHundredPercent() {
        when(repository.findClientLegalForm(CLIENT_ID)).thenReturn(Optional.of(UboWriteService.LEGAL_FORM_ENTITY));
        when(repository.totalActiveOwnership(CLIENT_ID, null)).thenReturn(new BigDecimal("60.00"));

        final GeneralPlatformDomainRuleException e = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.create(CLIENT_ID, command("{\"uboName\": \"A. Owner\", \"ownershipPercentage\": 40.5}")));
        assertEquals("error.msg.client.ubo.ownership.exceeds.100", e.getGlobalisationMessageCode());
        verify(repository, never()).insert(any(), anyLong(), anyLong(), any());
    }

    @Test
    void onlyOrganisationsHaveBeneficialOwners() {
        when(repository.findClientLegalForm(CLIENT_ID)).thenReturn(Optional.of(1));

        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.create(CLIENT_ID, command("{\"uboName\": \"A. Owner\", \"ownershipPercentage\": 40}")));
    }

    @Test
    void ownershipMustBeAboveZeroAndAtMostOneHundred() {
        when(repository.findClientLegalForm(CLIENT_ID)).thenReturn(Optional.of(UboWriteService.LEGAL_FORM_ENTITY));

        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.create(CLIENT_ID, command("{\"uboName\": \"A. Owner\", \"ownershipPercentage\": 0}")));
        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.create(CLIENT_ID, command("{\"uboName\": \"A. Owner\", \"ownershipPercentage\": 100.01}")));
        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.create(CLIENT_ID, command("{\"ownershipPercentage\": 10}")));
    }

    private static JsonCommand command(String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }
}
