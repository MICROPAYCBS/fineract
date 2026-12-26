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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import com.micropay.fineract.client.industry.service.ProhibitedIndustryRule;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.IdentityType;
import org.apache.fineract.portfolio.client.domain.IdentityTypeRepository;
import org.apache.fineract.portfolio.client.exception.ClientMustBePendingToBeActivatedException;
import org.apache.fineract.portfolio.client.service.ClientAssignmentWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientContactValidationService;
import org.apache.fineract.portfolio.client.service.ClientIdentifierValidationService;
import org.apache.fineract.portfolio.client.service.ClientLifecycleWritePlatformService;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;

/** The steps from draft to active, and the check of a document number against its identity type. */
class MicropayClientSubmitAndIdentifierTest {

    private final ClientRepositoryWrapper clients = mock(ClientRepositoryWrapper.class);
    private final MicropayClientCreateUpdateWriteService writes = mock(MicropayClientCreateUpdateWriteService.class);
    private final ClientLifecycleWritePlatformService lifecycle = mock(ClientLifecycleWritePlatformService.class);
    private final ClientContactValidationService contacts = mock(ClientContactValidationService.class);
    private final ClientIdentifierValidationService identifiers = mock(ClientIdentifierValidationService.class);
    private final ProhibitedIndustryRule industryRule = mock(ProhibitedIndustryRule.class);
    private final MicropayClientWritePlatformServiceJpaRepositoryImpl service = new MicropayClientWritePlatformServiceJpaRepositoryImpl(
            mock(PlatformSecurityContext.class), this.clients, this.writes, this.lifecycle,
            mock(ClientAssignmentWritePlatformService.class), this.contacts, this.identifiers, this.industryRule);
    private final Client client = mock(Client.class);
    private final JsonCommand command = JsonCommand.from("{}");

    private final IdentityTypeRepository types = mock(IdentityTypeRepository.class);
    private final IdentityType type = mock(IdentityType.class, Answers.RETURNS_DEFAULTS);
    private final MicropayClientIdentifierValidationServiceImpl validation = new MicropayClientIdentifierValidationServiceImpl(this.types,
            mock(ClientIdentifierRepository.class), new FromJsonHelper());

    @Test
    void onlyADraftIsSubmitted() {
        when(this.clients.findOneWithNotFoundDetection(4L)).thenReturn(this.client);
        when(this.client.getExternalId()).thenReturn(ExternalId.empty());
        assertEquals(4L, this.service.submitClient(4L, this.command).getClientId());
        verify(this.client).submit();
        verify(this.clients).saveAndFlush(this.client);

        when(this.client.isNotDraft()).thenReturn(true);
        assertThrows(RuntimeException.class, () -> this.service.submitClient(4L, this.command));
        verify(this.client).submit();
    }

    @Test
    void activationNeedsAPendingClientThatIsComplete() {
        when(this.clients.findOneWithNotFoundDetection(4L)).thenReturn(this.client);
        when(this.client.getCustomerClassId()).thenReturn(null);
        this.service.activateClient(4L, this.command);
        verify(this.writes, never()).validateCustomerClassReadinessForActivation(any());
        verify(this.lifecycle).activateClient(4L, this.command);

        when(this.client.getCustomerClassId()).thenReturn(3L);
        doThrow(new PlatformApiDataValidationException(List.of())).when(this.contacts).validateMandatoryContactsForClient(4L);
        assertThrows(PlatformApiDataValidationException.class, () -> this.service.activateClient(4L, this.command));
        verify(this.writes).validateCustomerClassReadinessForActivation(this.client);

        when(this.client.isNotPending()).thenReturn(true);
        assertThrows(ClientMustBePendingToBeActivatedException.class, () -> this.service.activateClient(4L, this.command));
        verify(this.lifecycle).activateClient(4L, this.command);
    }

    @Test
    void activationStopsAtAProhibitedIndustryThatIsNotApproved() {
        when(this.clients.findOneWithNotFoundDetection(4L)).thenReturn(this.client);
        when(this.client.getCustomerClassId()).thenReturn(null);
        when(this.client.getSubIndustryId()).thenReturn(7L);
        doThrow(new IllegalStateException("not approved")).when(this.industryRule).requireAllowed(4L, 7L);
        assertThrows(IllegalStateException.class, () -> this.service.activateClient(4L, this.command));
        verify(this.lifecycle, never()).activateClient(any(), any());
    }

    @Test
    void aDocumentNumberMustFitItsType() {
        when(this.types.findByCodeValueId(40L)).thenReturn(Optional.of(this.type));
        when(this.type.getStatus()).thenReturn("active");
        assertDoesNotThrow(() -> this.validation.validateDocumentKey(40L, "anything"));
        when(this.type.getValidationRegex()).thenReturn("C[MF][0-9]{4}");
        assertDoesNotThrow(() -> this.validation.validateDocumentKey(40L, " CM1234 "));
        assertDoesNotThrow(() -> this.validation.validateDocumentKey(null, "x"));
        assertDoesNotThrow(() -> this.validation.validateDocumentKey(40L, " "));
        assertDoesNotThrow(() -> this.validation.validateDocumentKey(41L, "x"));

        assertThat(refusal("CM12345")).isEqualTo("Document number does not match the required format for `selected identity type`.");
        final CodeValue nationalId = mock(CodeValue.class);
        when(nationalId.getLabel()).thenReturn("National ID");
        when(this.type.getCodeValue()).thenReturn(nationalId);
        assertThat(refusal("x")).contains("`National ID`");
        when(this.type.getExample()).thenReturn("CM1234");
        assertThat(refusal("x")).isEqualTo("Document number must match the required format. Example: CM1234");
        when(this.type.getFormatDescription()).thenReturn("CM and 4 digits.");
        assertThat(refusal("x")).isEqualTo("CM and 4 digits. Example: CM1234");
        when(this.type.getExample()).thenReturn(null);
        assertThat(refusal("x")).isEqualTo("CM and 4 digits.");
        when(this.type.getValidationMessage()).thenReturn("Check the card");
        assertThat(refusal("x")).isEqualTo("Check the card");
        when(this.type.getValidationRegex()).thenReturn("[");
        assertThat(refusal("x")).isEqualTo("Identity type validation regex is invalid.");
        when(this.type.getStatus()).thenReturn("INACTIVE");
        assertDoesNotThrow(() -> this.validation.validateDocumentKey(40L, "x"));
    }

    @Test
    void onlyCompleteIdentifiersCount() {
        final var payload = JsonParser.parseString("{\"clientIdentifiers\":[3,{\"documentTypeId\":40},{\"documentTypeId\":0,"
                + "\"documentKey\":\"x\"},{\"documentTypeId\":40,\"documentKey\":\" \"},{\"documentKey\":\"x\"}]}");
        assertThrows(PlatformApiDataValidationException.class,
                () -> this.validation.validateAtLeastOneIdentifierForPersonCreate(payload, 1));
        assertDoesNotThrow(() -> this.validation.validateAtLeastOneIdentifierForPersonCreate(payload, null));
        assertDoesNotThrow(() -> this.validation.validateAtLeastOneIdentifierForPersonClient(null, 1));
        assertDoesNotThrow(() -> this.validation.validateAtLeastOneIdentifierForPersonClient(4L, 2));
    }

    private String refusal(final String number) {
        return assertThrows(PlatformApiDataValidationException.class, () -> this.validation.validateDocumentKey(40L, number)).getErrors()
                .get(0).getDefaultUserMessage();
    }
}
