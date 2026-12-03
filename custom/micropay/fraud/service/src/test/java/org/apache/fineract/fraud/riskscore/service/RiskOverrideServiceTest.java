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
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.StoredRiskOverride;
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
class RiskOverrideServiceTest {

    private static final Long CLIENT_ID = 7L;
    private static final Long CHECKER = 2L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private RiskScoreRepository repository;
    @Mock
    private RiskScoreService scoreService;

    private RiskOverrideService underTest;

    @BeforeEach
    void setUp() {
        final AppUser user = mock(AppUser.class);
        org.mockito.Mockito.lenient().when(user.getId()).thenReturn(CHECKER);
        org.mockito.Mockito.lenient().when(context.authenticatedUser()).thenReturn(user);
        underTest = new RiskOverrideService(context, repository, new RiskScoreDataValidator(new FromJsonHelper()), scoreService);
    }

    @Test
    void theUserWhoAskedCannotApprove() {
        when(repository.findOverride(5L)).thenReturn(Optional.of(pending(5L, CHECKER)));

        final GeneralPlatformDomainRuleException e = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.approve(CLIENT_ID, 5L, command("{}")));
        assertEquals("error.msg.client.risk.override.same.user", e.getGlobalisationMessageCode());
        verify(repository, never()).decideOverride(anyLong(), any(), anyLong(), any(), any());
    }

    @Test
    void approvingReplacesTheOverrideInForceAndRescores() {
        when(repository.findOverride(5L)).thenReturn(Optional.of(pending(5L, 1L)));
        when(repository.findOverrideByStatus(CLIENT_ID, RiskOverrideStatus.ACTIVE)).thenReturn(Optional.of(
                new StoredRiskOverride(3L, CLIENT_ID, RiskTier.MEDIUM, "Earlier", null, RiskOverrideStatus.ACTIVE, 1L)));
        when(scoreService.recalculate(CLIENT_ID, RiskScoreConstants.TRIGGER_OVERRIDE))
                .thenReturn(Optional.of(new RiskScoreService.Outcome(CLIENT_ID, 20, RiskTier.LOW, RiskTier.HIGH, true)));

        final var result = underTest.approve(CLIENT_ID, 5L, command("{\"note\": \"Agreed\"}"));

        verify(repository).endOverride(eq(3L), eq(RiskOverrideStatus.SUPERSEDED), eq(CHECKER), any());
        verify(repository).decideOverride(eq(5L), eq(RiskOverrideStatus.ACTIVE), eq(CHECKER), eq("Agreed"), any());
        assertEquals("HIGH", result.getChanges().get("effectiveTier"));
    }

    @Test
    void aRejectionNeedsANote() {
        assertThrows(org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException.class,
                () -> underTest.reject(CLIENT_ID, 5L, command("{}")));
    }

    @Test
    void onlyOneOverrideWaitsAtATime() {
        when(repository.clientExists(CLIENT_ID)).thenReturn(true);
        when(repository.findOverrideByStatus(CLIENT_ID, RiskOverrideStatus.PENDING)).thenReturn(Optional.of(pending(5L, 1L)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.request(CLIENT_ID, RiskTier.HIGH, "Again", null, CHECKER));
    }

    @Test
    void anOverrideOfAnotherCustomerIsNotFound() {
        when(repository.findOverride(5L)).thenReturn(Optional.of(new StoredRiskOverride(5L, 99L, RiskTier.HIGH, "x", null,
                RiskOverrideStatus.PENDING, 1L)));
        assertThrows(org.apache.fineract.fraud.riskscore.exception.RiskScoreNotFoundException.class,
                () -> underTest.approve(CLIENT_ID, 5L, command("{}")));
    }

    private static StoredRiskOverride pending(Long id, Long requestedBy) {
        return new StoredRiskOverride(id, CLIENT_ID, RiskTier.HIGH, "Adverse media", null, RiskOverrideStatus.PENDING, requestedBy);
    }

    private static JsonCommand command(String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }
}
