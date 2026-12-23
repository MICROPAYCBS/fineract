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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.api.IdentityTypeConstants;
import org.apache.fineract.portfolio.client.data.ClientIdentifierCreateRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierCreateResponse;
import org.apache.fineract.portfolio.client.data.ClientIdentifierDeleteRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierDeleteResponse;
import org.apache.fineract.portfolio.client.data.ClientIdentifierUpdateRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierUpdateResponse;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientIdentifier;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.exception.ClientIdentifierNotFoundException;
import org.apache.fineract.portfolio.client.service.ClientIdentifierValidationService;
import org.apache.fineract.portfolio.client.service.ClientIdentifierWriteService;
import org.apache.fineract.portfolio.client.service.ClientIdentifierWriteServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Client identifiers with Micropay's identity rules.
 * <p>
 * Upstream's {@link ClientIdentifierWriteServiceImpl} does the work (it already carries Micropay's status rules).
 * Before it runs, this service checks that the document type is one of the customer identifier types
 * ({@link IdentityTypeConstants#CUSTOMER_IDENTIFIER_CODE_NAME}, where upstream accepts any code value) and that the
 * document key fits that type ({@link ClientIdentifierValidationService}). It also creates the identifiers sent inside
 * a client create request ({@link #addClientIdentifiers}).
 */
@Service
public class MicropayClientIdentifierWriteServiceImpl implements ClientIdentifierWriteService {

    private static final String DOCUMENT_TYPE_ID = "documentTypeId";
    /** The fields read from each entry of a client create request's identifiers. */
    private static final List<String> FIELDS = List.of(DOCUMENT_TYPE_ID, "documentKey", "status", "description", "issuanceDate",
            "expiryDate", "locale", "dateFormat");

    private final ClientIdentifierWriteService delegate;
    private final ClientIdentifierRepository clientIdentifierRepository;
    private final CodeValueRepositoryWrapper codeValueRepository;
    private final ClientIdentifierValidationService clientIdentifierValidationService;
    private final Validator validator;

    public MicropayClientIdentifierWriteServiceImpl(final ClientRepositoryWrapper clientRepositoryWrapper,
            final ClientIdentifierRepository clientIdentifierRepository, final CodeValueRepositoryWrapper codeValueRepository,
            final ClientIdentifierValidationService clientIdentifierValidationService, final Validator validator) {
        this.delegate = new ClientIdentifierWriteServiceImpl(clientRepositoryWrapper, clientIdentifierRepository, codeValueRepository);
        this.clientIdentifierRepository = clientIdentifierRepository;
        this.codeValueRepository = codeValueRepository;
        this.clientIdentifierValidationService = clientIdentifierValidationService;
        this.validator = validator;
    }

    @Transactional
    @Override
    public ClientIdentifierCreateResponse createClientIdentifier(final ClientIdentifierCreateRequest request) {
        if (request.getDocumentTypeId() != null) {
            final CodeValue documentType = customerIdentifierType(request.getDocumentTypeId());
            this.clientIdentifierValidationService.validateDocumentKey(documentType.getId(), request.getDocumentKey());
        }
        return this.delegate.createClientIdentifier(request);
    }

    @Transactional
    @Override
    public ClientIdentifierUpdateResponse updateClientIdentifier(final ClientIdentifierUpdateRequest request) {
        if (request.getDocumentTypeId() != null || request.getDocumentKey() != null) {
            final ClientIdentifier stored = this.clientIdentifierRepository.findById(request.getId())
                    .orElseThrow(() -> new ClientIdentifierNotFoundException(request.getId()));
            final Long documentTypeId = request.getDocumentTypeId() != null ? customerIdentifierType(request.getDocumentTypeId()).getId()
                    : stored.getDocumentType().getId();
            final String documentKey = request.getDocumentKey() != null ? request.getDocumentKey() : stored.getDocumentKey();
            this.clientIdentifierValidationService.validateDocumentKey(documentTypeId, documentKey);
        }
        return this.delegate.updateClientIdentifier(request);
    }

    @Transactional
    @Override
    public ClientIdentifierDeleteResponse deleteClientIdentifier(final ClientIdentifierDeleteRequest request) {
        return this.delegate.deleteClientIdentifier(request);
    }

    /**
     * Creates the identifiers in a client create request's {@code clientIdentifiers} array, with the same rules as
     * {@link #createClientIdentifier}. The client must already be saved. Every entry is read before any is saved: an
     * entry that is not an object, a field that is not a single value, or a document type that is not a number is
     * reported as a validation error (it used to fail with an HTTP 500).
     */
    @Transactional
    public void addClientIdentifiers(final Client client, final JsonCommand command) {
        final JsonArray identifiers = command.arrayOfParameterNamed(ClientApiConstants.clientIdentifiers);
        if (identifiers == null) {
            return;
        }
        for (final ClientIdentifierCreateRequest request : readCreateRequests(client.getId(), identifiers)) {
            final Set<ConstraintViolation<ClientIdentifierCreateRequest>> violations = this.validator.validate(request);
            if (!violations.isEmpty()) {
                throw new ConstraintViolationException(violations);
            }
            createClientIdentifier(request);
        }
    }

    private CodeValue customerIdentifierType(final Long documentTypeId) {
        return this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(IdentityTypeConstants.CUSTOMER_IDENTIFIER_CODE_NAME,
                documentTypeId);
    }

    private static List<ClientIdentifierCreateRequest> readCreateRequests(final Long clientId, final JsonArray identifiers) {
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("client");
        final List<ClientIdentifierCreateRequest> requests = new ArrayList<>();
        for (int i = 0; i < identifiers.size(); i++) {
            final JsonElement element = identifiers.get(i);
            if (element == null || !element.isJsonObject()) {
                validator.reset().parameter(ClientApiConstants.clientIdentifiers).failWithCode("must.contain.objects", i);
                continue;
            }
            final JsonObject json = element.getAsJsonObject();
            final int errorsBefore = errors.size();
            for (final String field : FIELDS) {
                final JsonElement value = json.get(field);
                if (value != null && !value.isJsonNull() && !value.isJsonPrimitive()) {
                    validator.reset().parameter(field).failWithCode("must.be.a.single.value", i);
                }
            }
            if (errors.size() == errorsBefore && !isLongOrBlank(stringValue(json, DOCUMENT_TYPE_ID))) {
                validator.reset().parameter(DOCUMENT_TYPE_ID).value(stringValue(json, DOCUMENT_TYPE_ID)).failWithCode("must.be.a.number",
                        i);
            }
            if (errors.size() == errorsBefore) {
                requests.add(toCreateRequest(clientId, json));
            }
        }
        if (!errors.isEmpty()) {
            throw new PlatformApiDataValidationException(errors);
        }
        return requests;
    }

    private static boolean isLongOrBlank(final String value) {
        if (value == null || value.isBlank()) {
            return true;
        }
        try {
            Long.parseLong(value.trim());
            return true;
        } catch (final NumberFormatException e) {
            return false;
        }
    }

    private static ClientIdentifierCreateRequest toCreateRequest(final Long clientId, final JsonObject json) {
        return ClientIdentifierCreateRequest.builder().clientId(clientId).documentTypeId(longValue(json, DOCUMENT_TYPE_ID))
                .documentKey(stringValue(json, "documentKey")).status(stringValue(json, "status"))
                .description(stringValue(json, "description")).issuanceDate(stringValue(json, "issuanceDate"))
                .expiryDate(stringValue(json, "expiryDate")).locale(stringValue(json, "locale")).dateFormat(stringValue(json, "dateFormat"))
                .build();
    }

    private static String stringValue(final JsonObject json, final String name) {
        final JsonElement value = json.get(name);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static Long longValue(final JsonObject json, final String name) {
        final String value = stringValue(json, name);
        return value == null || value.isBlank() ? null : Long.valueOf(value.trim());
    }
}
