/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.fraud.FraudApi;
import org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants;
import org.apache.fineract.fraud.ruleset.service.FraudRuleSetReadService;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.junit.jupiter.api.Test;

class FraudRuleSetApiResourceTest {

    private static final String ENTITY = FraudRuleSetConstants.ENTITY;

    private final FraudApi api = new FraudApi();
    private final FraudRuleSetReadService readService = mock(FraudRuleSetReadService.class);
    private final FraudRuleSetApiResource underTest = new FraudRuleSetApiResource(api.context(), readService, api.serializer(),
            api.commands());

    @Test
    void readsAreHandedOn() {
        underTest.list();
        verify(readService).list();
        underTest.effective();
        verify(readService).effective();
        underTest.get(4L);
        verify(readService).get(4L);
    }

    @Test
    void readingNeedsThePermission() {
        api.mayNotRead();
        assertThatThrownBy(underTest::list).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(underTest::effective).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.get(4L)).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void everyChangeIsLoggedAsACommandWithItsOwnPermission() {
        underTest.create("{\"a\":1}");
        underTest.update(4L, null);
        underTest.delete(4L);
        for (String command : new String[] { "submit", "Approve", "reject", "cancel" }) {
            underTest.act(4L, command, " ");
        }
        final var sent = api.sent(7);
        assertThat(sent).extracting(CommandWrapper::getTaskPermissionName).containsExactly("CREATE_" + ENTITY, "UPDATE_" + ENTITY,
                "DELETE_" + ENTITY, "SUBMIT_" + ENTITY, "APPROVE_" + ENTITY, "REJECT_" + ENTITY, "CANCEL_" + ENTITY);
        assertThat(sent).extracting(CommandWrapper::getEntityId).containsExactly(null, 4L, 4L, 4L, 4L, 4L, 4L);
        assertThat(sent.get(0).getJson()).isEqualTo("{\"a\":1}");
        assertThat(sent.subList(1, 7)).extracting(CommandWrapper::getJson).containsOnly("{}");

        assertThatThrownBy(() -> underTest.act(4L, "activate", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.act(4L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        api.sent(7);
    }
}
