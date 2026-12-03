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
package org.apache.fineract.fraud.riskscore.service;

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
import java.util.Optional;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.StoredRiskSettings;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RiskSettingsServiceTest {

    private static final Long USER = 2L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private RiskScoreRepository repository;

    private RiskSettingsService underTest;

    @BeforeEach
    void setUp() {
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(USER);
        when(context.authenticatedUser()).thenReturn(user);
        underTest = new RiskSettingsService(context, repository, new RiskScoreDataValidator(new FromJsonHelper()));
    }

    @Test
    void theCreatorOrLastEditorCannotActivate() {
        when(repository.findSettings(4L)).thenReturn(Optional.of(draft(USER, 1L)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.activate(4L, command("{}")));
        when(repository.findSettings(4L)).thenReturn(Optional.of(draft(1L, USER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.activate(4L, command("{}")));
        verify(repository, never()).activateSettings(anyLong(), anyLong(), any());
    }

    @Test
    void anotherUserActivates() {
        when(repository.findSettings(4L)).thenReturn(Optional.of(draft(1L, 1L)));
        underTest.activate(4L, command("{}"));
        verify(repository).activateSettings(eq(4L), eq(USER), any());
    }

    @Test
    void aNewVersionStartsFromTheOneInForce() {
        final RiskScoreSettings inForce = RiskScoreSettings.fromJson("{\"pepClient\": 30}");
        when(repository.findActiveSettings()).thenReturn(Optional.of(new StoredRiskSettings(1L, 1, "ACTIVE", null, inForce, 1L, 1L)));
        when(repository.nextSettingsVersion()).thenReturn(2);
        when(repository.insertSettings(eq(2), any(), eq("More cash weight"), eq(USER), any())).thenReturn(4L);

        final var result = underTest.create(command("{\"description\": \"More cash weight\", \"settings\": {\"cashIntensive\": 15}}"));

        assertEquals(4L, result.getResourceId());
        final RiskScoreSettings expected = RiskScoreSettings.fromJson("{\"pepClient\": 30, \"cashIntensive\": 15}");
        verify(repository).insertSettings(eq(2), eq(expected.toJson()), eq("More cash weight"), eq(USER), any());
    }

    @Test
    void onlyOneDraftAtATime() {
        when(repository.hasDraftSettings()).thenReturn(true);
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.create(command("{}")));
    }

    private static StoredRiskSettings draft(Long createdBy, Long lastModifiedBy) {
        return new StoredRiskSettings(4L, 2, "DRAFT", null, RiskScoreSettings.DEFAULTS, createdBy, lastModifiedBy);
    }

    private static JsonCommand command(String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }
}
