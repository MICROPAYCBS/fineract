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

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.address.data.AddressCreateRequest;
import org.apache.fineract.portfolio.address.data.AddressCreateResponse;
import org.apache.fineract.portfolio.address.data.AddressUpdateRequest;
import org.apache.fineract.portfolio.address.data.AddressUpdateResponse;
import org.apache.fineract.portfolio.address.domain.AddressRepository;
import org.apache.fineract.portfolio.address.exception.AddressNotFoundException;
import org.apache.fineract.portfolio.address.mapper.AddressMapper;
import org.apache.fineract.portfolio.address.service.AddressDomainService;
import org.apache.fineract.portfolio.address.service.AddressDomainServiceImpl;
import org.apache.fineract.portfolio.address.service.FieldConfigurationReadPlatformService;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientAddress;
import org.apache.fineract.portfolio.client.domain.ClientAddressRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.location.service.LocationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Client addresses with Micropay's primary-address rules.
 * <p>
 * Upstream's {@link AddressDomainServiceImpl} saves the address. Around it, this service keeps exactly one active
 * primary address per customer:
 * <ul>
 * <li>a new address is active unless {@code isActive} says otherwise (upstream: inactive);</li>
 * <li>a customer's first active address becomes primary, and {@code isPrimary} moves the primary flag to the address it
 * is set on;</li>
 * <li>an inactive address cannot be primary, and the primary flag cannot be taken off the customer's only address;</li>
 * <li>after every change, if no active address is primary, the first active one becomes primary.</li>
 * </ul>
 * The code of the village is saved with the address, worked out from its names (see {@link LocationService}).
 * <p>
 * An address can be added or changed only for a client of the user's own offices.
 * <p>
 * Create returns the address id (not the client-address link id), which the update endpoint takes.
 */
@Service
public class MicropayAddressDomainServiceImpl implements AddressDomainService {

    private static final String RESOURCE = "Address";
    private static final String IS_PRIMARY = "isPrimary";

    private final AddressDomainService delegate;
    private final ClientAddressRepository clientAddressRepository;
    private final ClientRepositoryWrapper clientRepositoryWrapper;
    private final LocationService locationService;
    // the nested address objects of a client create are read into the typed request the address endpoint takes
    private static final Gson GSON = new Gson();

    public MicropayAddressDomainServiceImpl(final Validator validator,
            final FieldConfigurationReadPlatformService fieldConfigurationReadPlatformService, final AddressRepository addressRepository,
            final ClientAddressRepository clientAddressRepository, final ClientRepositoryWrapper clientRepositoryWrapper,
            final CodeValueRepository codeValueRepository, final AddressMapper addressMapper, final LocationService locationService) {
        this.delegate = new AddressDomainServiceImpl(validator, fieldConfigurationReadPlatformService, addressRepository,
                clientAddressRepository, clientRepositoryWrapper, codeValueRepository, addressMapper);
        this.clientAddressRepository = clientAddressRepository;
        this.clientRepositoryWrapper = clientRepositoryWrapper;
        this.locationService = locationService;
    }

    @Override
    @Transactional
    public AddressCreateResponse create(final AddressCreateRequest request) {
        requireClientInUserScope(request.getClientId());
        return createAddress(request);
    }

    private AddressCreateResponse createAddress(final AddressCreateRequest request) {
        final AddressCreateResponse response = this.delegate.create(request);

        final ClientAddress clientAddress = this.clientAddressRepository.findById(response.getResourceId())
                .orElseThrow(() -> new AddressNotFoundException(request.getClientId()));
        if (request.getIsActive() == null) {
            clientAddress.setIs_active(true);
        }
        final boolean firstAddress = this.clientAddressRepository.countByClient_Id(request.getClientId()) == 1;
        if (Boolean.TRUE.equals(request.getIsPrimary()) || (firstAddress && clientAddress.isIs_active())) {
            applyPrimaryAddress(clientAddress);
        }
        this.clientAddressRepository.saveAndFlush(clientAddress);
        this.locationService.saveCodeOfAddress(clientAddress.getAddress().getId());
        ensureClientHasPrimaryAddress(request.getClientId());

        return AddressCreateResponse.builder().resourceId(clientAddress.getAddress().getId()).clientId(response.getClientId()).build();
    }

    @Override
    @Transactional
    public AddressUpdateResponse update(final AddressUpdateRequest request) {
        requireClientInUserScope(request.getClientId());
        final AddressUpdateResponse response = this.delegate.update(request);

        final ClientAddress clientAddress = this.clientAddressRepository.findByClientIdAndAddressId(request.getClientId(),
                request.getAddressId());
        if (Boolean.FALSE.equals(request.getIsActive()) && clientAddress.isPrimary()) {
            clientAddress.setPrimary(false);
        }
        if (request.getIsPrimary() != null) {
            if (request.getIsPrimary()) {
                applyPrimaryAddress(clientAddress);
            } else {
                if (clientAddress.isPrimary() && this.clientAddressRepository.countByClient_Id(request.getClientId()) <= 1) {
                    throw validationError("primary.address.required",
                            "Customer must have a primary address. Mark another address as primary before removing this one.");
                }
                clientAddress.setPrimary(false);
            }
        }
        this.clientAddressRepository.saveAndFlush(clientAddress);
        this.locationService.saveCodeOfAddress(clientAddress.getAddress().getId());
        ensureClientHasPrimaryAddress(request.getClientId());
        return response;
    }

    /**
     * Creates the addresses in a client create request's {@code address} array. At most one of them may be marked
     * primary, and it must be active.
     */
    @Transactional
    public void addClientAddresses(final Client client, final JsonCommand command) {
        final JsonArray addresses = command.arrayOfParameterNamed(ClientApiConstants.address);
        if (addresses == null) {
            return;
        }
        final List<AddressCreateRequest> requests = new ArrayList<>();
        for (final JsonElement address : addresses) {
            final AddressCreateRequest request = readAddressCreateRequest(address);
            request.setClientId(client.getId());
            requests.add(request);
        }
        final List<AddressCreateRequest> primaries = requests.stream().filter(r -> Boolean.TRUE.equals(r.getIsPrimary())).toList();
        if (primaries.size() > 1) {
            throw validationError("multiple.primary.addresses.not.allowed", "Only one address may be marked as primary.");
        }
        if (!primaries.isEmpty() && Boolean.FALSE.equals(primaries.getFirst().getIsActive())) {
            throw inactiveAddressCannotBePrimary();
        }
        for (final AddressCreateRequest request : requests) {
            createAddress(request);
        }
    }

    /** As for a client update: only clients of the user's own offices, even where the user may view other branches. */
    private void requireClientInUserScope(final Long clientId) {
        this.clientRepositoryWrapper.findOneInUserScope(clientId, false);
    }

    private AddressCreateRequest readAddressCreateRequest(final JsonElement address) {
        try {
            return GSON.fromJson(address, AddressCreateRequest.class);
        } catch (final JsonParseException e) {
            throw new PlatformApiDataValidationException("validation.msg.client.address.invalid", "Invalid address in the request.",
                    ClientApiConstants.address, e);
        }
    }

    private void ensureClientHasPrimaryAddress(final Long clientId) {
        final List<ClientAddress> addresses = this.clientAddressRepository.findByClient_Id(clientId);
        for (final ClientAddress address : addresses) {
            if (address.isPrimary() && !address.isIs_active()) {
                address.setPrimary(false);
                this.clientAddressRepository.saveAndFlush(address);
            }
        }
        final boolean hasActivePrimary = addresses.stream().anyMatch(a -> a.isPrimary() && a.isIs_active());
        if (!hasActivePrimary) {
            final Optional<ClientAddress> firstActive = addresses.stream().filter(ClientAddress::isIs_active).findFirst();
            if (firstActive.isPresent()) {
                applyPrimaryAddress(firstActive.get());
                this.clientAddressRepository.saveAndFlush(firstActive.get());
            }
        }
    }

    private void applyPrimaryAddress(final ClientAddress clientAddress) {
        if (!clientAddress.isIs_active()) {
            throw inactiveAddressCannotBePrimary();
        }
        clearOtherPrimaryAddresses(clientAddress.getClient().getId(), clientAddress.getId());
        clientAddress.setPrimary(true);
    }

    /**
     * Clears primary on all other addresses for the client and flushes each change before the new primary is saved, so
     * the partial unique index on (client_id) WHERE is_primary is not violated during flush ordering.
     */
    private void clearOtherPrimaryAddresses(final Long clientId, final Long exceptClientAddressId) {
        for (final ClientAddress other : this.clientAddressRepository.findByClient_IdAndIsPrimary(clientId, true)) {
            if (exceptClientAddressId == null || !other.getId().equals(exceptClientAddressId)) {
                other.setPrimary(false);
                this.clientAddressRepository.saveAndFlush(other);
            }
        }
    }

    private static PlatformApiDataValidationException inactiveAddressCannotBePrimary() {
        return validationError("inactive.address.cannot.be.primary", "An inactive address cannot be marked as primary.");
    }

    private static PlatformApiDataValidationException validationError(final String code, final String message) {
        final List<ApiParameterError> errors = new ArrayList<>();
        new DataValidatorBuilder(errors).resource(RESOURCE).reset().parameter(IS_PRIMARY).failWithCode(code, message);
        return new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.", errors);
    }
}
