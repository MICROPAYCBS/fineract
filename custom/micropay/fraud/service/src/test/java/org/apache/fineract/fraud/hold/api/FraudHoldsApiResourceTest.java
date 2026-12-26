/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.fraud.FraudApi;
import org.apache.fineract.fraud.hold.data.FraudHoldEntityType;
import org.apache.fineract.fraud.hold.data.FraudHoldStatus;
import org.apache.fineract.fraud.hold.service.FraudHoldReadService;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.junit.jupiter.api.Test;

class FraudHoldsApiResourceTest {

    private final FraudApi api = new FraudApi();
    private final FraudHoldReadService readService = mock(FraudHoldReadService.class);
    private final FraudHoldsApiResource underTest = new FraudHoldsApiResource(api.context(), readService, api.serializer(), api.commands());

    @Test
    void theListTakesItsFiltersInAnyCase() {
        underTest.retrieveHolds("savings_account", 5L, " Active ", 10);
        verify(readService).retrieveHolds(FraudHoldEntityType.SAVINGS_ACCOUNT, 5L, FraudHoldStatus.ACTIVE, 10);
        underTest.retrieveHolds(null, null, " ", null);
        verify(readService).retrieveHolds(null, null, null, null);
        underTest.retrieveHold(3L);
        verify(readService).retrieveHold(3L);
    }

    @Test
    void anUnknownFilterValueIsRefusedAndNotIgnored() {
        assertThatThrownBy(() -> underTest.retrieveHolds("SHARE", null, null, null)).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.retrieveHolds(null, null, "LOST", null)).isInstanceOf(UnrecognizedQueryParamException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void readingNeedsThePermission() {
        api.mayNotRead();
        assertThatThrownBy(() -> underTest.retrieveHolds(null, null, null, null)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.retrieveHold(3L)).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void placingAndReleasingAreCommandsWithTheirOwnPermissions() {
        underTest.createHold("{\"a\":1}");
        underTest.releaseHold(3L, "RELEASE", " ");
        final var sent = api.sent(2);
        assertThat(sent).extracting(CommandWrapper::getTaskPermissionName).containsExactly("CREATE_FRAUD_HOLD", "RELEASE_FRAUD_HOLD");
        assertThat(sent.get(1).getEntityId()).isEqualTo(3L);
        assertThat(sent.get(1).getJson()).isEqualTo("{}");

        assertThatThrownBy(() -> underTest.releaseHold(3L, "extend", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.releaseHold(3L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        api.sent(2);
    }
}
