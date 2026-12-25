/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.StoredRiskOverride;
import org.apache.fineract.fraud.riskscore.data.StoredRiskScore;
import org.apache.fineract.fraud.riskscore.service.RiskOverrideService;
import org.apache.fineract.fraud.riskscore.service.RiskScoreRepository;
import org.apache.fineract.fraud.riskscore.service.RiskScoreService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.hooks.event.HookEvent;
import org.apache.fineract.infrastructure.hooks.event.HookEventSource;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What the listener does with the events of processed commands. */
class RiskScoreHookEventTest {

    private static final String PROFILE_EDIT = "{\"clientId\": 7, \"request\": {\"customerRiskProfileId\": 31}}";

    private final RiskScoreService scores = mock(RiskScoreService.class);
    private final RiskOverrideService overrides = mock(RiskOverrideService.class);
    private final RiskScoreRepository repository = mock(RiskScoreRepository.class);
    private final RiskScoreHookListener underTest = new RiskScoreHookListener(scores, overrides, repository);
    private final AppUser user = mock(AppUser.class);

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        when(user.getId()).thenReturn(4L);
        when(repository.profileValues()).thenReturn(Map.of(31L, "High", 32L, "Unheard of"));
        final StoredRiskScore stored = mock(StoredRiskScore.class);
        when(stored.effectiveTier()).thenReturn(RiskTier.LOW);
        when(repository.findScore(7L)).thenReturn(Optional.of(stored));
        when(repository.findOverrideByStatus(7L, RiskOverrideStatus.PENDING)).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aChangeToTheCustomerRecalculatesTheScore() {
        send("COMPLIANCEPROFILE", "UPDATE", "{\"clientId\": 7}");
        verify(scores).recalculateSeparately(7L, "COMPLIANCEPROFILE_UPDATE");
        assertThat(ThreadLocalContextUtil.getTenant()).isNull();
        verifyNoInteractions(overrides);
    }

    @Test
    void otherEventsFailedCommandsAndUnknownCustomersAreLeftAlone() {
        send("SAVINGSACCOUNT", "DEPOSIT", "{\"clientId\": 7}");
        send("CLIENT", "UPDATE", "{\"clientId\": 7, \"status\": \"Exception\"}");
        send("CLIENTUBO", "CREATE", "{\"clientId\": \"seven\"}");
        send("CLIENT", "CREATE", "not json");
        verifyNoInteractions(scores, overrides);
    }

    @Test
    void aFailureIsNotPassedOn() {
        doThrow(new IllegalStateException("down")).when(scores).recalculateSeparately(anyLong(), any());
        assertThatCode(() -> send("CLIENT", "ACTIVATE", "{\"response\": {\"clientId\": 7}}")).doesNotThrowAnyException();
    }

    @Test
    void aRiskProfileChangedOnTheCustomerBecomesAnOverrideRequest() {
        send("CLIENT", "UPDATE", PROFILE_EDIT);
        verify(overrides).request(eq(7L), eq(RiskTier.HIGH), contains("High"), isNull(), eq(4L));
        verify(scores).recalculateSeparately(7L, "CLIENT_UPDATE");
    }

    @Test
    void noOverrideIsAskedForWhenItWouldChangeNothing() {
        send("CLIENT", "UPDATE", "{\"clientId\": 7, \"request\": {\"customerRiskProfileId\": 32}}");
        send("CLIENT", "UPDATE", "{\"clientId\": 7, \"request\": {\"firstname\": \"A\"}}");
        send("CLIENT", "UPDATE", "{\"clientId\": 7}");
        when(repository.findOverrideByStatus(7L, RiskOverrideStatus.PENDING)).thenReturn(Optional.of(mock(StoredRiskOverride.class)));
        send("CLIENT", "UPDATE", PROFILE_EDIT);
        verify(overrides, never()).request(any(), any(), any(), any(), any());
    }

    private void send(String entity, String action, String payload) {
        FraudDatabase.signIn();
        underTest
                .onApplicationEvent(new HookEvent(new HookEventSource(entity, action), payload, user, ThreadLocalContextUtil.getContext()));
    }
}
