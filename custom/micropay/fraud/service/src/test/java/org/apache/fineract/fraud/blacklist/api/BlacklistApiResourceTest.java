/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.fraud.FraudApi;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.fraud.blacklist.service.BlacklistReadService;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository.BlacklistFilter;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BlacklistApiResourceTest {

    private final FraudApi api = new FraudApi();
    private final BlacklistReadService readService = mock(BlacklistReadService.class);
    private final BlacklistApiResource underTest = new BlacklistApiResource(api.context(), readService, api.serializer(), api.commands());
    private final ClientBlacklistApiResource ofClient = new ClientBlacklistApiResource(api.context(), readService, api.serializer(),
            api.commands());

    @Test
    void theListTakesItsFiltersInAnyCase() {
        underTest.retrieveEntries(" active ", 2L, 3L, "watchlist", " pep ", true, false, 4L, "okello", 5000, -1);
        assertThat(filter()).isEqualTo(new BlacklistFilter(BlacklistStatus.ACTIVE, 2L, 3L, BlacklistSourceType.WATCHLIST, BlacklistFlag.PEP,
                true, false, 4L, "okello", 1000, 0));
    }

    @Test
    void blankFiltersAreLeftOut() {
        underTest.retrieveEntries(" ", null, null, "", " ", null, null, null, null, null, null);
        assertThat(filter()).isEqualTo(new BlacklistFilter(null, null, null, null, null, null, null, null, null, 50, 0));
    }

    @Test
    void anUnknownFilterValueIsRefusedAndNotIgnored() {
        assertThatThrownBy(() -> underTest.retrieveEntries("LOST", null, null, null, null, null, null, null, null, null, null))
                .isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.retrieveEntries(null, null, null, "RUMOUR", null, null, null, null, null, null, null))
                .isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> underTest.retrieveEntries(null, null, null, null, "blockEverything", null, null, null, null, null, null))
                .isInstanceOf(UnrecognizedQueryParamException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void readingNeedsThePermission() {
        api.mayNotRead();
        assertThatThrownBy(() -> underTest.retrieveEntries(null, null, null, null, null, null, null, null, null, null, null))
                .isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> underTest.retrieveCategory(1L)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> ofClient.retrieveEntries(1L)).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> ofClient.retrieveEntry(1L, 2L)).isInstanceOf(NoAuthorizationException.class);
        verifyNoInteractions(readService);
    }

    @Test
    void anIdentificationNumberCanBeCheckedByThoseWhoCreateCustomers() {
        holdsOnly("CREATE_CLIENT");
        underTest.check("CM123");
        verify(readService).check("CM123");
        // but the lists stay closed to them
        assertThatThrownBy(underTest::retrieveCategories).isInstanceOf(NoAuthorizationException.class);

        holdsOnly("READ_CLIENT");
        assertThatThrownBy(() -> underTest.check("CM123")).isInstanceOf(NoAuthorizationException.class);
    }

    @Test
    void categoriesAreReadWithTheirOwnOrTheBlacklistPermission() {
        for (String permission : new String[] { "READ_CLIENTBLACKLIST", "READ_BLACKLISTCATEGORY", "ALL_FUNCTIONS_READ" }) {
            holdsOnly(permission);
            underTest.retrieveCategories();
        }
        verify(readService, org.mockito.Mockito.times(3)).retrieveCategories();
        underTest.retrieveCategory(6L);
        verify(api.user()).validateHasReadPermission("BLACKLISTCATEGORY");
        verify(readService).retrieveCategory(6L);
    }

    @Test
    void aCustomersEntriesAreReadForThatCustomer() {
        ofClient.retrieveEntries(1L);
        verify(readService).retrieveClientEntries(1L);
        ofClient.retrieveEntry(1L, 2L);
        verify(readService).retrieveEntry(1L, 2L);
    }

    @Test
    void everyChangeIsLoggedAsACommandWithItsOwnPermission() {
        underTest.createCategory("{\"a\":1}");
        underTest.updateCategory(6L, "{}");
        ofClient.createEntry(1L, "{\"b\":1}");
        ofClient.updateEntry(1L, 2L, "{}");
        ofClient.removeEntry(1L, 2L, "Remove", null);

        final var sent = api.sent(5);
        assertThat(sent).extracting(CommandWrapper::getTaskPermissionName).containsExactly("CREATE_BLACKLISTCATEGORY",
                "UPDATE_BLACKLISTCATEGORY", "CREATE_CLIENTBLACKLIST", "UPDATE_CLIENTBLACKLIST", "REMOVE_CLIENTBLACKLIST");
        assertThat(sent).extracting(CommandWrapper::getEntityId).containsExactly(null, 6L, null, 2L, 2L);
        assertThat(sent).extracting(CommandWrapper::getClientId).containsExactly(null, null, 1L, 1L, 1L);
        assertThat(sent.get(0).getJson()).isEqualTo("{\"a\":1}");
        assertThat(sent.get(4).getJson()).isEqualTo("{}");

        assertThatThrownBy(() -> ofClient.removeEntry(1L, 2L, "approve", "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        assertThatThrownBy(() -> ofClient.removeEntry(1L, 2L, null, "{}")).isInstanceOf(UnrecognizedQueryParamException.class);
        api.sent(5);
    }

    private BlacklistFilter filter() {
        final ArgumentCaptor<BlacklistFilter> filter = ArgumentCaptor.forClass(BlacklistFilter.class);
        verify(readService).retrieveEntries(filter.capture());
        return filter.getValue();
    }

    private void holdsOnly(String permission) {
        when(api.user().hasNotPermissionForAnyOf(any(String[].class))).thenAnswer(
                call -> Arrays.stream(call.getArguments()).map(String::valueOf).noneMatch(Set.of(permission)::contains));
    }
}
