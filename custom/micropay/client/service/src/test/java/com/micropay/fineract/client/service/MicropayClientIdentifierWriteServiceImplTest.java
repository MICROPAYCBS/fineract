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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.codes.exception.CodeValueNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.api.IdentityTypeConstants;
import org.apache.fineract.portfolio.client.data.ClientIdentifierCreateRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierCreateResponse;
import org.apache.fineract.portfolio.client.data.ClientIdentifierDeleteRequest;
import org.apache.fineract.portfolio.client.data.ClientIdentifierDeleteResponse;
import org.apache.fineract.portfolio.client.data.ClientIdentifierUpdateRequest;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientIdentifier;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.exception.ClientIdentifierNotFoundException;
import org.apache.fineract.portfolio.client.service.ClientIdentifierValidationService;
import org.apache.fineract.portfolio.client.service.ClientIdentifierWriteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Micropay's identity rules around upstream's client identifier service (a mocked delegate here): the document type
 * must be one of the customer identifier types, and the document key must fit that type, before upstream saves
 * anything. Also the identifiers sent inside a client create request.
 */
@ExtendWith(MockitoExtension.class)
class MicropayClientIdentifierWriteServiceImplTest {

    private static final long CLIENT_ID = 21L;
    private static final long NATIONAL_ID = 40L;
    private static final long PASSPORT = 41L;
    private static final long IDENTIFIER_ID = 9L;
    private static final String NIN = "CM90012345ABCD";

    @Mock
    private ClientIdentifierRepository identifierRepository;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;
    @Mock
    private ClientIdentifierValidationService keyValidation;
    @Mock
    private Validator validator;
    @Mock
    private ClientIdentifierWriteService delegate;

    private MicropayClientIdentifierWriteServiceImpl service;

    @BeforeEach
    void setUp() {
        this.service = new MicropayClientIdentifierWriteServiceImpl(mock(ClientRepositoryWrapper.class), this.identifierRepository,
                this.codeValueRepository, this.keyValidation, this.validator);
        // upstream's service is built inside the constructor; the tests put a mock in its place
        ReflectionTestUtils.setField(this.service, "delegate", this.delegate);

        customerType(NATIONAL_ID);
        customerType(PASSPORT);
        lenient()
                .when(this.codeValueRepository
                        .findOneByCodeNameAndIdWithNotFoundDetection(eq(IdentityTypeConstants.CUSTOMER_IDENTIFIER_CODE_NAME), eq(99L)))
                .thenThrow(new CodeValueNotFoundException(IdentityTypeConstants.CUSTOMER_IDENTIFIER_CODE_NAME, 99L));
    }

    private void customerType(final long id) {
        final CodeValue type = mock(CodeValue.class);
        lenient().when(type.getId()).thenReturn(id);
        lenient()
                .when(this.codeValueRepository
                        .findOneByCodeNameAndIdWithNotFoundDetection(IdentityTypeConstants.CUSTOMER_IDENTIFIER_CODE_NAME, id))
                .thenReturn(type);
    }

    private void stored(final long typeId, final String key) {
        final CodeValue type = mock(CodeValue.class);
        lenient().when(type.getId()).thenReturn(typeId);
        final ClientIdentifier identifier = mock(ClientIdentifier.class);
        lenient().when(identifier.getDocumentType()).thenReturn(type);
        lenient().when(identifier.getDocumentKey()).thenReturn(key);
        when(this.identifierRepository.findById(IDENTIFIER_ID)).thenReturn(Optional.of(identifier));
    }

    private void keyRejected(final long typeId, final String key) {
        doThrow(new PlatformApiDataValidationException(List.of(ApiParameterError
                .parameterErrorWithValue("validation.msg.client.identifier.invalid.format", "Wrong format", "documentKey", key))))
                .when(this.keyValidation).validateDocumentKey(typeId, key);
    }

    private static ClientIdentifierCreateRequest create(final Long typeId, final String key) {
        return ClientIdentifierCreateRequest.builder().clientId(CLIENT_ID).documentTypeId(typeId).documentKey(key).status("ACTIVE").build();
    }

    private static ClientIdentifierUpdateRequest update(final Long typeId, final String key) {
        return ClientIdentifierUpdateRequest.builder().clientId(CLIENT_ID).id(IDENTIFIER_ID).documentTypeId(typeId).documentKey(key)
                .build();
    }

    // ---- create

    @Test
    void identifierOfACustomerTypeWithAFittingKeyIsSaved() {
        final ClientIdentifierCreateRequest request = create(NATIONAL_ID, NIN);
        final ClientIdentifierCreateResponse saved = new ClientIdentifierCreateResponse();
        when(this.delegate.createClientIdentifier(request)).thenReturn(saved);

        assertSame(saved, this.service.createClientIdentifier(request));

        final InOrder order = inOrder(this.keyValidation, this.delegate);
        order.verify(this.keyValidation).validateDocumentKey(NATIONAL_ID, NIN);
        order.verify(this.delegate).createClientIdentifier(request);
    }

    @Test
    void identifierOfATypeThatIsNotACustomerIdentifierTypeIsRefused() {
        assertThrows(CodeValueNotFoundException.class, () -> this.service.createClientIdentifier(create(99L, NIN)));

        verifyNoInteractions(this.keyValidation, this.delegate);
    }

    @Test
    void identifierWhoseKeyDoesNotFitItsTypeIsRefused() {
        keyRejected(NATIONAL_ID, "12345");

        assertThrows(PlatformApiDataValidationException.class, () -> this.service.createClientIdentifier(create(NATIONAL_ID, "12345")));

        verifyNoInteractions(this.delegate);
    }

    @Test
    void identifierWithoutATypeIsLeftToUpstreamsValidation() {
        final ClientIdentifierCreateRequest request = create(null, NIN);

        this.service.createClientIdentifier(request);

        verifyNoInteractions(this.codeValueRepository, this.keyValidation);
        verify(this.delegate).createClientIdentifier(request);
    }

    // ---- update

    @Test
    void newTypeAndKeyAreCheckedTogether() {
        stored(NATIONAL_ID, NIN);
        final ClientIdentifierUpdateRequest request = update(PASSPORT, "B1234567");

        this.service.updateClientIdentifier(request);

        verify(this.keyValidation).validateDocumentKey(PASSPORT, "B1234567");
        verify(this.delegate).updateClientIdentifier(request);
    }

    @Test
    void newKeyIsCheckedAgainstTheStoredType() {
        stored(PASSPORT, "B1234567");

        this.service.updateClientIdentifier(update(null, "B7654321"));

        verify(this.keyValidation).validateDocumentKey(PASSPORT, "B7654321");
        verify(this.codeValueRepository, never()).findOneByCodeNameAndIdWithNotFoundDetection(anyString(), anyLong());
    }

    @Test
    void newTypeIsCheckedAgainstTheStoredKey() {
        stored(NATIONAL_ID, NIN);
        keyRejected(PASSPORT, NIN);

        assertThrows(PlatformApiDataValidationException.class, () -> this.service.updateClientIdentifier(update(PASSPORT, null)));

        verifyNoInteractions(this.delegate);
    }

    @Test
    void changingToATypeThatIsNotACustomerIdentifierTypeIsRefused() {
        stored(NATIONAL_ID, NIN);

        assertThrows(CodeValueNotFoundException.class, () -> this.service.updateClientIdentifier(update(99L, null)));

        verifyNoInteractions(this.keyValidation, this.delegate);
    }

    @Test
    void updateOfAnUnknownIdentifierIsRefused() {
        when(this.identifierRepository.findById(IDENTIFIER_ID)).thenReturn(Optional.empty());

        assertThrows(ClientIdentifierNotFoundException.class, () -> this.service.updateClientIdentifier(update(null, NIN)));

        verifyNoInteractions(this.delegate);
    }

    @Test
    void updateThatLeavesTypeAndKeyAloneIsNotChecked() {
        final ClientIdentifierUpdateRequest request = ClientIdentifierUpdateRequest.builder().clientId(CLIENT_ID).id(IDENTIFIER_ID)
                .description("Renewed").build();

        this.service.updateClientIdentifier(request);

        verifyNoInteractions(this.identifierRepository, this.keyValidation);
        verify(this.delegate).updateClientIdentifier(request);
    }

    @Test
    void deleteIsUpstreams() {
        final ClientIdentifierDeleteRequest request = ClientIdentifierDeleteRequest.builder().clientId(CLIENT_ID).id(IDENTIFIER_ID).build();
        final ClientIdentifierDeleteResponse deleted = new ClientIdentifierDeleteResponse();
        when(this.delegate.deleteClientIdentifier(request)).thenReturn(deleted);

        assertSame(deleted, this.service.deleteClientIdentifier(request));
    }

    // ---- identifiers sent with a new client

    private static JsonCommand clientCreate(final String identifiers) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.arrayOfParameterNamed(ClientApiConstants.clientIdentifiers))
                .thenReturn(identifiers == null ? null : JsonParser.parseString(identifiers).getAsJsonArray());
        return command;
    }

    private static Client newClient() {
        final Client client = mock(Client.class);
        when(client.getId()).thenReturn(CLIENT_ID);
        return client;
    }

    @Test
    void identifiersSentWithANewClientAreCheckedAndSavedForThatClient() {
        this.service.addClientIdentifiers(newClient(),
                clientCreate("[{\"documentTypeId\":40,\"documentKey\":\"" + NIN + "\",\"status\":\"ACTIVE\",\"description\":\"NIN\"},"
                        + "{\"documentTypeId\":\" 41 \",\"documentKey\":\"B1234567\",\"expiryDate\":\"01 January 2030\","
                        + "\"locale\":\"en\",\"dateFormat\":\"dd MMMM yyyy\",\"issuanceDate\":null}]"));

        final ArgumentCaptor<ClientIdentifierCreateRequest> saved = ArgumentCaptor.forClass(ClientIdentifierCreateRequest.class);
        verify(this.delegate, times(2)).createClientIdentifier(saved.capture());
        final ClientIdentifierCreateRequest nin = saved.getAllValues().get(0);
        assertThat(nin.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(nin.getDocumentTypeId()).isEqualTo(NATIONAL_ID);
        assertThat(nin.getDocumentKey()).isEqualTo(NIN);
        assertThat(nin.getStatus()).isEqualTo("ACTIVE");
        assertThat(nin.getDescription()).isEqualTo("NIN");
        final ClientIdentifierCreateRequest passport = saved.getAllValues().get(1);
        assertThat(passport.getDocumentTypeId()).isEqualTo(PASSPORT);
        assertThat(passport.getExpiryDate()).isEqualTo("01 January 2030");
        assertThat(passport.getIssuanceDate()).isNull();
        verify(this.validator, times(2)).validate(any(ClientIdentifierCreateRequest.class));
        verify(this.keyValidation).validateDocumentKey(NATIONAL_ID, NIN);
        verify(this.keyValidation).validateDocumentKey(PASSPORT, "B1234567");
    }

    @Test
    @SuppressWarnings("unchecked")
    void identifierFailingBeanValidationStopsTheClientCreate() {
        final ConstraintViolation<ClientIdentifierCreateRequest> violation = mock(ConstraintViolation.class);
        when(this.validator.validate(any(ClientIdentifierCreateRequest.class))).thenReturn(Set.of(violation));

        assertThrows(ConstraintViolationException.class,
                () -> this.service.addClientIdentifiers(newClient(), clientCreate("[{\"documentTypeId\":40}]")));

        verifyNoInteractions(this.delegate);
    }

    @Test
    void newClientWithoutIdentifiersSavesNone() {
        this.service.addClientIdentifiers(mock(Client.class), clientCreate(null));

        verifyNoInteractions(this.validator, this.delegate);
    }

    @Test
    void blankDocumentTypeIsTreatedAsNone() {
        this.service.addClientIdentifiers(newClient(), clientCreate("[{\"documentTypeId\":\"  \",\"documentKey\":\"X1\"}]"));

        final ArgumentCaptor<ClientIdentifierCreateRequest> saved = ArgumentCaptor.forClass(ClientIdentifierCreateRequest.class);
        verify(this.delegate).createClientIdentifier(saved.capture());
        assertThat(saved.getValue().getDocumentTypeId()).isNull();
        verifyNoInteractions(this.keyValidation);
    }

    // ---- malformed identifiers sent with a new client: validation errors, not HTTP 500

    private PlatformApiDataValidationException refusedClientCreate(final String identifiers) {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.addClientIdentifiers(newClient(), clientCreate(identifiers)));
        verifyNoInteractions(this.validator, this.keyValidation, this.delegate);
        return refused;
    }

    private static List<String> codes(final PlatformApiDataValidationException refused) {
        return refused.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList();
    }

    @Test
    void entryThatIsNotAnObjectIsAValidationError() {
        final PlatformApiDataValidationException refused = refusedClientCreate(
                "[{\"documentTypeId\":40,\"documentKey\":\"" + NIN + "\"},\"" + NIN + "\"]");

        assertThat(codes(refused)).containsExactly("validation.msg.client.clientIdentifiers.must.contain.objects");
        assertThat(refused.getErrors().get(0).getParameterName()).isEqualTo(ClientApiConstants.clientIdentifiers);
    }

    @Test
    void documentTypeThatIsNotANumberIsAValidationError() {
        for (String type : List.of("\"National ID\"", "40.5", "\"99999999999999999999\"", "true")) {
            final PlatformApiDataValidationException refused = refusedClientCreate(
                    "[{\"documentTypeId\":" + type + ",\"documentKey\":\"" + NIN + "\"}]");

            assertThat(codes(refused)).as(type).containsExactly("validation.msg.client.documentTypeId.must.be.a.number");
        }
    }

    @Test
    void fieldThatIsNotASingleValueIsAValidationError() {
        final PlatformApiDataValidationException refused = refusedClientCreate(
                "[{\"documentTypeId\":[40],\"documentKey\":{\"value\":\"" + NIN + "\"}}]");

        assertThat(codes(refused)).containsExactly("validation.msg.client.documentTypeId.must.be.a.single.value",
                "validation.msg.client.documentKey.must.be.a.single.value");
    }

    @Test
    void everyMalformedEntryIsReportedAndNoneIsSaved() {
        final PlatformApiDataValidationException refused = refusedClientCreate(
                "[null,{\"documentTypeId\":\"abc\"},{\"documentTypeId\":40,\"documentKey\":\"" + NIN + "\"},{\"status\":{}}]");

        assertThat(codes(refused)).containsExactly("validation.msg.client.clientIdentifiers.must.contain.objects",
                "validation.msg.client.documentTypeId.must.be.a.number", "validation.msg.client.status.must.be.a.single.value");
    }
}
