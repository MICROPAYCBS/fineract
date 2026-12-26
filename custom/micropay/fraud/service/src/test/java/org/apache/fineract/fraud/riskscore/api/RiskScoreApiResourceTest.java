/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.fraud.FraudApi;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.service.RiskScoreReadService;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.junit.jupiter.api.Test;

class RiskScoreApiResourceTest {

    private final FraudApi api = new FraudApi();
    private final RiskScoreReadService readService = mock(RiskScoreReadService.class);
    private final RiskScoreApiResource underTest = new RiskScoreApiResource(api.context(), readService, api.serializer(), api.commands());
    private final ClientRiskScoreApiResource ofClient = new ClientRiskScoreApiResource(api.context(), readService, api.serializer(),
            api.commands());

    @Test
    void theListTakesSeveralLevels() {
        underTest.listClients("high,Medium", true, false, 4L, "okello", "score", 0, 20);
        verify(readService).list(List.of(RiskTier.HIGH, RiskTier.MEDIUM), true, false, 4L, "okello", "score", 0, 20);
        underTest.listClients(" ", null, null, null, null, null, null, null);
        verify(readService).list(List.of(), null, null, null, null, null, null, null);
        assertThatThrownBy(() -> underTest.listClients("HIGH,EXTREME", null, null, null, null, null, null, null))
                .isInstanceOf(UnrecognizedQueryParamException.class);
    }

    @Test
    void changesAreAskedForSinceATimeInUtc() {
        final LocalDateTime nine = LocalDateTime.of(2026, 12, 3, 9, 0);
        underTest.tierChanges("2026-12-03T12:00:00+03:00", 1L, 10);
        verify(readService).tierChanges(nine, 1L, 10);
        underTest.tierChanges("2026-12-03T09:00:00Z", 2L, 10);
        verify(readService).tierChanges(nine, 2L, 10);
        underTest.tierChanges("2026-12-03T09:00", 3L, 10);
        verify(readService).tierChanges(nine, 3L, 10);
        underTest.tierChanges(" ", null, null);
        verify(readService).tierChanges(LocalDateTime.of(1970, 1, 1, 0, 0), null, null);
        assertThatThrownBy(() -> underTest.tierChanges("yesterday", null, null)).isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void readingNeedsThePermission() {
        api.mayNotRead();
        assertThatThrownBy(() -> underTest.listClients(null, null, null, null, null, null, null, null))
                .isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.tierChanges(null, null, null)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(underTest::settings).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(underTest::countries).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> ofClient.retrieve(1L)).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void settingsAndCountriesHaveTheirOwnReadPermission() {
        underTest.settings();
        verify(api.user()).validateHasReadPermission("RISKSCORESETTINGS");
        verify(readService).settings();
        underTest.countries();
        verify(api.user()).validateHasReadPermission("COUNTRYRISK");
        verify(readService).countries();
        ofClient.retrieve(1L);
        verify(api.user()).validateHasReadPermission("CLIENTRISKSCORE");
        verify(readService).retrieveClient(1L);
    }

    @Test
    void everyChangeOfTheSettingsIsACommandWithItsOwnPermission() {
        underTest.reportSignals("{\"a\":1}");
        underTest.createSettings("{}");
        underTest.updateSettings(5L, "{}");
        underTest.activateSettings(5L, "Activate", null);
        underTest.deleteSettings(5L);
        underTest.updateCountry(6L, "{}");
        final var sent = api.sent(6);
        assertThat(sent).extracting(CommandWrapper::getTaskPermissionName).containsExactly("UPDATE_CLIENTRISKSIGNAL",
                "CREATE_RISKSCORESETTINGS", "UPDATE_RISKSCORESETTINGS", "ACTIVATE_RISKSCORESETTINGS", "DELETE_RISKSCORESETTINGS",
                "UPDATE_COUNTRYRISK");
        assertThat(sent).extracting(CommandWrapper::getEntityId).containsExactly(null, null, 5L, 5L, 5L, 6L);
        assertThat(sent.get(0).getJson()).isEqualTo("{\"a\":1}");
        assertThat(sent.get(3).getJson()).isEqualTo("{}");

        assertThatThrownBy(() -> underTest.activateSettings(5L, "retire", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        api.sent(6);
    }

    @Test
    void everyChangeOfACustomersScoreIsACommandWithItsOwnPermission() {
        ofClient.action(1L, "Recalculate", null);
        ofClient.action(1L, "review", "{\"note\":\"x\"}");
        ofClient.requestOverride(1L, "{}");
        ofClient.overrideAction(1L, 8L, "approve", null);
        ofClient.overrideAction(1L, 8L, "Reject", "{}");
        ofClient.overrideAction(1L, 8L, "remove", "{}");
        final var sent = api.sent(6);
        assertThat(sent).extracting(CommandWrapper::getTaskPermissionName).containsExactly("RECALCULATE_CLIENTRISKSCORE",
                "REVIEW_CLIENTRISKSCORE", "CREATE_CLIENTRISKOVERRIDE", "APPROVE_CLIENTRISKOVERRIDE", "REJECT_CLIENTRISKOVERRIDE",
                "REMOVE_CLIENTRISKOVERRIDE");
        assertThat(sent).extracting(CommandWrapper::getClientId).containsOnly(1L);
        assertThat(sent).extracting(CommandWrapper::getEntityId).containsExactly(1L, 1L, null, 8L, 8L, 8L);
        assertThat(sent.get(5).getHref()).isEqualTo("/clients/1/riskscore/overrides/8?command=remove");

        assertThatThrownBy(() -> ofClient.action(1L, "forget", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> ofClient.action(1L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> ofClient.overrideAction(1L, 8L, "create", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> ofClient.overrideAction(1L, 8L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        api.sent(6);
    }
}
