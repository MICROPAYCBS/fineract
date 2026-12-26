/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.portfolio.address.data.AddressCreateRequest;
import org.apache.fineract.portfolio.address.data.AddressCreateResponse;
import org.apache.fineract.portfolio.address.data.AddressUpdateRequest;
import org.apache.fineract.portfolio.address.data.AddressUpdateResponse;
import org.apache.fineract.portfolio.address.domain.Address;
import org.apache.fineract.portfolio.address.domain.AddressRepository;
import org.apache.fineract.portfolio.address.mapper.AddressMapper;
import org.apache.fineract.portfolio.address.service.AddressDomainService;
import org.apache.fineract.portfolio.address.service.FieldConfigurationReadPlatformService;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientAddress;
import org.apache.fineract.portfolio.client.domain.ClientAddressRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.location.service.LocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Micropay's primary-address rules around upstream's address service. Upstream saves the address (a mocked delegate
 * here); the client's addresses are kept in a list that the mocked repository reads and writes, so each test can check
 * the one rule that matters: a customer with an active address has exactly one primary address, and it is active.
 */
@ExtendWith(MockitoExtension.class)
class MicropayAddressDomainServiceImplTest {

    private static final long CLIENT_ID = 21L;

    @Mock
    private ClientAddressRepository repository;
    @Mock
    private AddressDomainService delegate;
    @Mock
    private ClientRepositoryWrapper clients;
    @Mock
    private LocationService locations;

    private MicropayAddressDomainServiceImpl service;
    private Client client;
    /** The client's addresses, as the repository holds them. */
    private final List<ClientAddress> addresses = new ArrayList<>();
    /** Every address flushed, in order. */
    private final List<String> flushes = new ArrayList<>();
    private long nextId = 100;

    @BeforeEach
    void setUp() {
        this.service = new MicropayAddressDomainServiceImpl(mock(Validator.class), mock(FieldConfigurationReadPlatformService.class),
                mock(AddressRepository.class), this.repository, this.clients, mock(CodeValueRepository.class), mock(AddressMapper.class),
                this.locations);
        // upstream's service is built inside the constructor; the tests put a mock in its place
        ReflectionTestUtils.setField(this.service, "delegate", this.delegate);

        this.client = mock(Client.class);
        lenient().when(this.client.getId()).thenReturn(CLIENT_ID);

        lenient().when(this.repository.findById(anyLong()))
                .thenAnswer(a -> this.addresses.stream().filter(x -> x.getId().equals(a.getArgument(0))).findFirst());
        lenient().when(this.repository.countByClient_Id(CLIENT_ID)).thenAnswer(a -> (long) this.addresses.size());
        lenient().when(this.repository.findByClient_Id(CLIENT_ID)).thenAnswer(a -> new ArrayList<>(this.addresses));
        lenient().when(this.repository.findByClient_IdAndIsPrimary(CLIENT_ID, true))
                .thenAnswer(a -> this.addresses.stream().filter(ClientAddress::isPrimary).toList());
        lenient().when(this.repository.findByClientIdAndAddressId(anyLong(), anyLong())).thenAnswer(
                a -> this.addresses.stream().filter(x -> x.getAddress().getId().equals(a.getArgument(1))).findFirst().orElse(null));
        lenient().when(this.repository.saveAndFlush(any())).thenAnswer(a -> {
            final ClientAddress saved = a.getArgument(0);
            this.flushes.add(name(saved) + (saved.isPrimary() ? "+primary" : ""));
            return saved;
        });

        // upstream: saves the address, inactive unless isActive is true, never primary; returns the client-address id
        lenient().when(this.delegate.create(any())).thenAnswer(a -> {
            final AddressCreateRequest request = a.getArgument(0);
            final ClientAddress created = existing(Boolean.TRUE.equals(request.getIsActive()), false);
            return AddressCreateResponse.builder().resourceId(created.getId()).clientId(CLIENT_ID).build();
        });
        lenient().when(this.delegate.update(any())).thenAnswer(a -> {
            final AddressUpdateRequest request = a.getArgument(0);
            final ClientAddress updated = this.addresses.stream().filter(x -> x.getAddress().getId().equals(request.getAddressId()))
                    .findFirst().orElseThrow();
            if (request.getIsActive() != null) {
                updated.setIs_active(request.getIsActive());
            }
            return new AddressUpdateResponse();
        });
    }

    /** An address the client already has; its address id is its link id + 1000. */
    private ClientAddress existing(final boolean active, final boolean primary) {
        final long id = this.nextId++;
        final Address address = mock(Address.class);
        lenient().when(address.getId()).thenReturn(id + 1000);
        final ClientAddress clientAddress = ClientAddress.fromJson(active, primary, this.client, address, null);
        clientAddress.setId(id);
        this.addresses.add(clientAddress);
        return clientAddress;
    }

    private static String name(final ClientAddress address) {
        return "address" + address.getId();
    }

    private static long addressId(final ClientAddress address) {
        return address.getAddress().getId();
    }

    private AddressCreateRequest newAddress(final Boolean active, final Boolean primary) {
        return AddressCreateRequest.builder().clientId(CLIENT_ID).isActive(active).isPrimary(primary).build();
    }

    private AddressUpdateRequest change(final ClientAddress address, final Boolean active, final Boolean primary) {
        return AddressUpdateRequest.builder().clientId(CLIENT_ID).addressId(addressId(address)).isActive(active).isPrimary(primary).build();
    }

    private ClientAddress byLinkId(final long id) {
        return this.addresses.stream().filter(a -> a.getId() == id).findFirst().orElseThrow();
    }

    private void assertOnePrimary(final ClientAddress primary) {
        assertThat(this.addresses).filteredOn(ClientAddress::isPrimary).containsExactly(primary);
        assertThat(primary.isIs_active()).isTrue();
    }

    private static void assertRefused(final PlatformApiDataValidationException refused, final String code) {
        assertThat(refused.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getUserMessageGlobalisationCode()).isEqualTo("validation.msg.Address.isPrimary." + code);
            assertThat(error.getParameterName()).isEqualTo("isPrimary");
        });
    }

    // ---- location code

    @Test
    void theLocationCodeIsSavedAfterTheAddressIsFlushed() {
        final ClientAddress home = existing(true, true);

        final Long created = this.service.create(newAddress(null, null)).getResourceId();
        this.service.update(change(home, null, null));

        final InOrder order = inOrder(this.repository, this.locations);
        order.verify(this.repository).saveAndFlush(any());
        order.verify(this.locations).saveCodeOfAddress(created);
        order.verify(this.repository).saveAndFlush(home);
        order.verify(this.locations).saveCodeOfAddress(addressId(home));
    }

    // ---- office limit

    @Test
    void addressesOfAClientOfAnotherOfficeCannotBeAddedOrChanged() {
        final ClientAddress home = existing(true, true);
        when(this.clients.findOneInUserScope(CLIENT_ID, false)).thenThrow(new NoAuthorizationException("other office"));

        assertThrows(NoAuthorizationException.class, () -> this.service.create(newAddress(null, null)));
        assertThrows(NoAuthorizationException.class, () -> this.service.update(change(home, false, null)));

        verify(this.delegate, never()).create(any());
        verify(this.delegate, never()).update(any());
        assertThat(this.flushes).isEmpty();
    }

    // ---- create

    @Test
    void firstAddressIsActiveAndPrimaryAndItsAddressIdIsReturned() {
        final AddressCreateResponse response = this.service.create(newAddress(null, null));

        final ClientAddress created = this.addresses.getFirst();
        assertThat(created.isIs_active()).isTrue();
        assertOnePrimary(created);
        assertThat(response.getResourceId()).isEqualTo(addressId(created)).isNotEqualTo(created.getId());
        assertThat(response.getClientId()).isEqualTo(CLIENT_ID);
    }

    @Test
    void laterAddressIsActiveButLeavesThePrimaryWhereItIs() {
        final ClientAddress home = existing(true, true);

        this.service.create(newAddress(null, null));

        assertThat(this.addresses.get(1).isIs_active()).isTrue();
        assertOnePrimary(home);
    }

    @Test
    void newAddressMarkedPrimaryTakesThePrimaryFlag() {
        final ClientAddress home = existing(true, true);

        this.service.create(newAddress(null, true));

        final ClientAddress created = this.addresses.get(1);
        assertOnePrimary(created);
        // the old primary is cleared and flushed before the new one is saved (unique index on the primary address)
        assertThat(this.flushes).startsWith(name(home), name(created) + "+primary");
    }

    @Test
    void newInactiveAddressCannotBePrimary() {
        existing(true, true);

        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.create(newAddress(false, true)));

        assertRefused(refused, "inactive.address.cannot.be.primary");
        assertThat(this.flushes).isEmpty();
    }

    @Test
    void firstAddressCreatedInactiveIsNotPrimary() {
        this.service.create(newAddress(false, null));

        assertThat(this.addresses.getFirst().isIs_active()).isFalse();
        assertThat(this.addresses.getFirst().isPrimary()).isFalse();
    }

    @Test
    void firstActiveAddressBecomesPrimaryWhenOnlyInactiveOnesExisted() {
        existing(false, false);

        this.service.create(newAddress(true, null));

        assertOnePrimary(this.addresses.get(1));
    }

    // ---- update

    @Test
    void addressMarkedPrimaryTakesTheFlagFromTheOldOne() {
        final ClientAddress home = existing(true, true);
        final ClientAddress work = existing(true, false);

        this.service.update(change(work, null, true));

        assertOnePrimary(work);
        assertThat(this.flushes).startsWith(name(home), name(work) + "+primary");
    }

    @Test
    void inactiveAddressCannotBeMarkedPrimary() {
        final ClientAddress home = existing(true, true);
        final ClientAddress old = existing(false, false);

        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.update(change(old, null, true)));

        assertRefused(refused, "inactive.address.cannot.be.primary");
        assertThat(home.isPrimary()).isTrue();
    }

    @Test
    void addressCannotBeDeactivatedAndMadePrimaryAtOnce() {
        existing(true, true);
        final ClientAddress work = existing(true, false);

        assertThrows(PlatformApiDataValidationException.class, () -> this.service.update(change(work, false, true)));
    }

    @Test
    void deactivatingThePrimaryAddressMovesTheFlagToAnActiveOne() {
        final ClientAddress home = existing(true, true);
        existing(false, false);
        final ClientAddress work = existing(true, false);

        this.service.update(change(home, false, null));

        assertThat(home.isPrimary()).isFalse();
        assertOnePrimary(work);
    }

    @Test
    void deactivatingTheOnlyAddressLeavesNoPrimary() {
        final ClientAddress home = existing(true, true);

        this.service.update(change(home, false, null));

        assertThat(home.isIs_active()).isFalse();
        assertThat(home.isPrimary()).isFalse();
    }

    @Test
    void primaryFlagCannotBeTakenOffTheOnlyAddress() {
        final ClientAddress home = existing(true, true);

        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.update(change(home, null, false)));

        assertRefused(refused, "primary.address.required");
        assertThat(home.isPrimary()).isTrue();
    }

    @Test
    void takingThePrimaryFlagOffStillLeavesOneActivePrimary() {
        final ClientAddress home = existing(true, true);
        final ClientAddress work = existing(true, false);

        this.service.update(change(home, null, false));

        // the first active address is made primary again; which one that is depends on the order the database returns
        assertThat(this.addresses).filteredOn(ClientAddress::isPrimary).hasSize(1).allMatch(ClientAddress::isIs_active);
        assertThat(List.of(home, work)).filteredOn(ClientAddress::isPrimary).hasSize(1);
    }

    @Test
    void unmarkingAnAddressThatIsNotPrimaryChangesNothing() {
        final ClientAddress home = existing(true, true);
        final ClientAddress work = existing(true, false);

        this.service.update(change(work, null, false));

        assertOnePrimary(home);
    }

    @Test
    void updateWithoutPrimaryOrActiveLeavesTheFlags() {
        final ClientAddress home = existing(true, true);
        existing(true, false);

        this.service.update(change(home, null, null));

        assertOnePrimary(home);
    }

    @Test
    void anInactivePrimaryLeftByOldDataIsRepaired() {
        final ClientAddress stale = existing(false, true);
        final ClientAddress home = existing(true, false);

        this.service.update(change(home, null, null));

        assertThat(stale.isPrimary()).isFalse();
        assertOnePrimary(home);
    }

    // ---- addresses sent with a new client

    private JsonCommand clientCreate(final String addresses) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.arrayOfParameterNamed(ClientApiConstants.address))
                .thenReturn(addresses == null ? null : JsonParser.parseString(addresses).getAsJsonArray());
        return command;
    }

    @Test
    void addressesSentWithANewClientAreCreatedForThatClient() {
        this.service.addClientAddresses(this.client,
                clientCreate("[{\"street\":\"Plot 1\",\"addressTypeId\":15},{\"street\":\"Plot 2\",\"isPrimary\":true}]"));

        assertThat(this.addresses).hasSize(2);
        assertOnePrimary(this.addresses.get(1));
        final ArgumentCaptor<AddressCreateRequest> requests = ArgumentCaptor.forClass(AddressCreateRequest.class);
        verify(this.delegate, times(2)).create(requests.capture());
        assertThat(requests.getAllValues()).extracting(AddressCreateRequest::getClientId).containsOnly(CLIENT_ID);
        assertThat(requests.getAllValues()).extracting(AddressCreateRequest::getStreet).containsExactly("Plot 1", "Plot 2");
    }

    @Test
    void newClientWithoutAddressesCreatesNone() {
        this.service.addClientAddresses(this.client, clientCreate(null));

        verify(this.delegate, never()).create(any());
    }

    @Test
    void onlyOneAddressOfANewClientMayBePrimary() {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.addClientAddresses(this.client, clientCreate("[{\"isPrimary\":true},{\"isPrimary\":true}]")));

        assertRefused(refused, "multiple.primary.addresses.not.allowed");
        verify(this.delegate, never()).create(any());
    }

    @Test
    void primaryAddressOfANewClientMustBeActive() {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class, () -> this.service
                .addClientAddresses(this.client, clientCreate("[{\"isActive\":true},{\"isPrimary\":true,\"isActive\":false}]")));

        assertRefused(refused, "inactive.address.cannot.be.primary");
        verify(this.delegate, never()).create(any());
    }

    @Test
    void addressThatIsNotAnObjectIsAValidationError() {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.addClientAddresses(this.client, clientCreate("[\"Plot 1, Kampala Road\"]")));

        assertThat(refused.getErrors()).extracting(e -> e.getUserMessageGlobalisationCode())
                .containsExactly("validation.msg.client.address.invalid");
        verify(this.delegate, never()).create(any());
    }

}
