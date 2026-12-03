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
package org.apache.fineract.fraud.ruleset.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.time.LocalDateTime;
import java.util.Optional;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSetData;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.data.StoredFraudRuleSet;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FraudRuleSetWriteServiceTest {

    private static final Long MAKER = 1L;
    private static final Long CHECKER = 2L;
    private static final Long VERSION = 7L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private FraudRuleSetRepository repository;

    private AppUser user;
    private FraudRuleSetWriteService underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        user = mock(AppUser.class);
        lenient().when(context.authenticatedUser()).thenReturn(user);
        underTest = new FraudRuleSetWriteService(context, repository, new FraudRuleSetDataValidator(new FromJsonHelper()));
    }

    @Test
    void aNewVersionCopiesTheOneInForceWithTheChanges() {
        signedIn(MAKER);
        final FraudRuleSettings inForce = FraudRuleSettings.DEFAULTS
                .with(JsonParser.parseString("{\"alerts\":{\"threshold\":45}}").getAsJsonObject());
        when(repository.findInForce(any())).thenReturn(Optional.of(stored(FraudRuleSetConstants.APPROVED, inForce, MAKER, null)));
        when(repository.nextVersion()).thenReturn(2);
        when(repository.insert(anyInt(), anyString(), any(), anyLong(), any())).thenReturn(VERSION);

        underTest.create(command("{\"settings\":{\"rules\":{\"ODD_HOURS\":{\"enabled\":false}}}}"));

        final ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repository).insert(eq(2), json.capture(), any(), eq(MAKER), any());
        final FraudRuleSettings saved = FraudRuleSettings.fromJson(json.getValue());
        assertEquals(45, saved.integer("alerts.threshold"));
        assertEquals(false, saved.flag("rules.ODD_HOURS.enabled"));
    }

    @Test
    void onlyOneVersionIsPreparedAtATime() {
        signedIn(MAKER);
        when(repository.hasOpenVersion()).thenReturn(true);
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.create(command("{}")));
    }

    @Test
    void aVersionIsApprovedOnlyBySomeoneWhoDidNotMakeOrSendIt() {
        signedIn(CHECKER);
        when(repository.find(VERSION))
                .thenReturn(Optional.of(stored(FraudRuleSetConstants.PENDING, FraudRuleSettings.DEFAULTS, MAKER, CHECKER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.approve(VERSION, command("{}")));
        signedIn(MAKER);
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.approve(VERSION, command("{}")));
        verify(repository, never()).approve(anyLong(), any(), anyLong(), any());
    }

    @Test
    void approvalForALaterTimeSchedulesTheVersion() {
        signedIn(CHECKER);
        when(repository.find(VERSION))
                .thenReturn(Optional.of(stored(FraudRuleSetConstants.PENDING, FraudRuleSettings.DEFAULTS, MAKER, MAKER)));
        final LocalDateTime later = DateUtils.getAuditLocalDateTime().plusDays(1).withNano(0);

        final var result = underTest.approve(VERSION, command("{\"effectiveFrom\":\"" + later + "Z\"}"));

        verify(repository).approve(eq(VERSION), eq(later), eq(CHECKER), any());
        assertEquals(FraudRuleSetConstants.SCHEDULED, result.getChanges().get("status"));

        // and approval without a time makes it active at once
        final var now = underTest.approve(VERSION, command("{}"));
        assertEquals(FraudRuleSetConstants.ACTIVE, now.getChanges().get("status"));
    }

    @Test
    void onlyDraftsChangeAndOnlyFutureVersionsAreCancelled() {
        signedIn(MAKER);
        when(repository.find(VERSION))
                .thenReturn(Optional.of(stored(FraudRuleSetConstants.PENDING, FraudRuleSettings.DEFAULTS, MAKER, MAKER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.update(VERSION, command("{\"description\":\"x\"}")));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.delete(VERSION, command("{}")));

        when(repository.find(VERSION)).thenReturn(Optional.of(new StoredFraudRuleSet(VERSION, 3, FraudRuleSetConstants.APPROVED, null,
                FraudRuleSettings.DEFAULTS, DateUtils.getAuditLocalDateTime().minusMinutes(1), MAKER, MAKER, MAKER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.cancel(VERSION, command("{}")));

        when(repository.find(VERSION)).thenReturn(Optional.of(new StoredFraudRuleSet(VERSION, 3, FraudRuleSetConstants.APPROVED, null,
                FraudRuleSettings.DEFAULTS, DateUtils.getAuditLocalDateTime().plusHours(1), MAKER, MAKER, MAKER)));
        underTest.cancel(VERSION, command("{}"));
        verify(repository).cancel(eq(VERSION), eq(MAKER), any());
    }

    @Test
    void aRejectedVersionGoesBackToADraftWithTheReason() {
        signedIn(CHECKER);
        when(repository.find(VERSION))
                .thenReturn(Optional.of(stored(FraudRuleSetConstants.PENDING, FraudRuleSettings.DEFAULTS, MAKER, MAKER)));
        underTest.reject(VERSION, command("{\"reason\":\"Threshold too low\"}"));
        verify(repository).reject(eq(VERSION), eq("Threshold too low"), eq(CHECKER), any());
    }

    @Test
    void shownStatusFollowsTheEffectiveTime() {
        final LocalDateTime now = LocalDateTime.of(2026, 12, 3, 9, 0);
        assertEquals(FraudRuleSetConstants.ACTIVE,
                FraudRuleSetReadService.withShownStatus(data(1L, "2026-12-01T00:00Z"), 1L, now).status());
        assertEquals(FraudRuleSetConstants.RETIRED,
                FraudRuleSetReadService.withShownStatus(data(2L, "2026-11-01T00:00Z"), 1L, now).status());
        assertEquals(FraudRuleSetConstants.SCHEDULED,
                FraudRuleSetReadService.withShownStatus(data(3L, "2026-12-03T09:05Z"), 1L, now).status());
    }

    private static FraudRuleSetData data(Long id, String effectiveFrom) {
        return new FraudRuleSetData(id, id.intValue(), FraudRuleSetConstants.APPROVED, null, null, effectiveFrom, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private void signedIn(Long userId) {
        lenient().when(user.getId()).thenReturn(userId);
    }

    private static StoredFraudRuleSet stored(String status, FraudRuleSettings settings, Long maker, Long sender) {
        return new StoredFraudRuleSet(VERSION, 2, status, null, settings, null, maker, maker, sender);
    }

    private static JsonCommand command(String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }
}
