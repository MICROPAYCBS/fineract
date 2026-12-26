/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ubo.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.fraud.FraudApi;
import org.apache.fineract.fraud.ubo.service.UboReadService;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.junit.jupiter.api.Test;

class ClientUboApiResourceTest {

    private final FraudApi api = new FraudApi();
    private final UboReadService readService = mock(UboReadService.class);
    private final ClientUboApiResource underTest = new ClientUboApiResource(api.context(), readService, api.serializer(), api.commands());

    @Test
    void readingNeedsThePermission() {
        underTest.retrieve(1L);
        verify(api.user()).validateHasReadPermission("CLIENTUBO");
        verify(readService).retrieve(1L);
    }

    @Test
    void ownersStayHiddenWithoutThePermission() {
        api.mayNotRead();
        assertThatThrownBy(() -> underTest.retrieve(1L)).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void everyChangeIsLoggedAsACommandWithItsOwnPermission() {
        underTest.create(1L, "{\"a\":1}");
        underTest.update(1L, 2L, "{\"b\":1}");
        underTest.deactivate(1L, 2L, "Deactivate", null);
        final var sent = api.sent(3);
        assertThat(sent).extracting(CommandWrapper::getTaskPermissionName).containsExactly("CREATE_CLIENTUBO", "UPDATE_CLIENTUBO",
                "DEACTIVATE_CLIENTUBO");
        assertThat(sent).extracting(CommandWrapper::getClientId).containsOnly(1L);
        assertThat(sent).extracting(CommandWrapper::getEntityId).containsExactly(null, 2L, 2L);
        assertThat(sent).extracting(CommandWrapper::getJson).containsExactly("{\"a\":1}", "{\"b\":1}", "{}");

        assertThatThrownBy(() -> underTest.deactivate(1L, 2L, "delete", null)).isInstanceOf(UnrecognizedQueryParamException.class);
        api.sent(3);
    }
}
