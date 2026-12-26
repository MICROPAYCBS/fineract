/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.privacy.erasure.ClientErasureService;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/** The erasure endpoints: which command each request becomes, and when the fraud engine is asked to forget. */
class PrivacyErasureApiResourceTest {

    private final ClientErasureService erasures = mock(ClientErasureService.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private PrivacyErasureApiResource underTest;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        underTest = new PrivacyErasureApiResource(erasures, mock(DefaultToApiJsonSerializer.class), commands);
        when(erasures.clientOf(5L)).thenReturn(21L);
    }

    @Test
    void thePageOfTheQueueIsKeptWithinItsLimits() {
        underTest.queue("QUEUED", 21L, null, null);
        verify(erasures).queue("QUEUED", 21L, 0, 50);
        underTest.queue(null, null, -4, 5000);
        verify(erasures).queue(null, null, 0, 200);
        underTest.queue(null, null, 10, 0);
        verify(erasures).queue(null, null, 10, 1);
    }

    @Test
    void readsAreHandedOn() {
        underTest.erasure(5L);
        verify(erasures).erasure(5L);
        underTest.clientStatus(21L);
        verify(erasures).clientStatus(21L);
        verifyNoInteractions(commands);
    }

    @Test
    void aRequestAndALegalHoldAreCommandsOnTheCustomer() {
        underTest.request(21L, " Request ", "{\"reason\":\"x\"}");
        underTest.legalHold(21L, null);
        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands, times(2)).logCommandSource(sent.capture());
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getTaskPermissionName).containsExactly("REQUEST_PRIVACYERASURE",
                "SET_LEGALHOLD");
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getClientId).containsOnly(21L);
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getJson).containsExactly("{\"reason\":\"x\"}", "{}");
        verify(erasures, never()).scrubInEngine(anyLong());
    }

    @Test
    void theFraudEngineForgetsOnlyAfterAnApproval() {
        underTest.decide(5L, "reject", "{\"reason\":\"x\"}");
        verify(erasures, never()).scrubInEngine(anyLong());

        underTest.decide(5L, "Approve", " ");
        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        final InOrder order = inOrder(commands, erasures);
        order.verify(commands, times(2)).logCommandSource(sent.capture());
        order.verify(erasures).scrubInEngine(5L);
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getTaskPermissionName).containsExactly("REJECT_PRIVACYERASURE",
                "APPROVE_PRIVACYERASURE");
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getEntityId).containsOnly(5L);
        assertThat(sent.getAllValues()).extracting(CommandWrapper::getClientId).containsOnly(21L);
    }

    @Test
    void aRefusedApprovalLeavesTheFraudEngineAlone() {
        when(commands.logCommandSource(any())).thenThrow(new GeneralPlatformDomainRuleException("error.msg.blocked", "blocked"));
        assertThatThrownBy(() -> underTest.decide(5L, "approve", "{}")).isInstanceOf(GeneralPlatformDomainRuleException.class);
        verify(erasures, never()).scrubInEngine(anyLong());
    }

    @Test
    void anUnknownCommandDoesNothing() {
        assertThatThrownBy(() -> underTest.request(21L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.request(21L, "approve", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.decide(5L, "request", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.decide(5L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        verifyNoInteractions(commands);
    }
}
