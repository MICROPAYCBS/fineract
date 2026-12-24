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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.portfolio.client.data.FamilyMemberCreateRequest;
import org.apache.fineract.portfolio.client.data.FamilyMemberDeleteRequest;
import org.apache.fineract.portfolio.client.data.FamilyMemberUpdateRequest;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembers;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembersRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.mapper.FamilyMemberCreateRequestMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Family members can be changed only for clients of the user's own offices. */
@ExtendWith(MockitoExtension.class)
class MicropayFamilyMemberWriteServiceImplTest {

    private static final Long CLIENT_ID = 21L;
    private static final Long MEMBER_ID = 5L;

    @Mock
    private ClientRepositoryWrapper clients;
    @Mock
    private ClientFamilyMembersRepository members;
    @Mock
    private CodeValueRepository codeValues;
    @Mock
    private FamilyMemberCreateRequestMapper mapper;

    @InjectMocks
    private MicropayFamilyMemberWriteServiceImpl service;

    @Test
    void aClientOfAnotherOfficeIsRefusedBeforeAnythingIsReadOrSaved() {
        when(this.clients.findOneInUserScope(CLIENT_ID, false)).thenThrow(new NoAuthorizationException("other office"));

        assertThrows(NoAuthorizationException.class,
                () -> this.service.createFamilyMember(FamilyMemberCreateRequest.builder().clientId(CLIENT_ID).build()));
        assertThrows(NoAuthorizationException.class,
                () -> this.service.updateFamilyMember(FamilyMemberUpdateRequest.builder().clientId(CLIENT_ID).id(MEMBER_ID).build()));
        assertThrows(NoAuthorizationException.class,
                () -> this.service.deleteFamilyMember(FamilyMemberDeleteRequest.builder().clientId(CLIENT_ID).id(MEMBER_ID).build()));

        verifyNoInteractions(this.members, this.mapper, this.codeValues);
    }

    @Test
    void aMemberOfAClientInTheUsersOfficesIsChanged() {
        final Client client = mock(Client.class);
        when(client.getId()).thenReturn(CLIENT_ID);
        final ClientFamilyMembers member = mock(ClientFamilyMembers.class);
        when(member.getClient()).thenReturn(client);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(this.members.findById(MEMBER_ID)).thenReturn(Optional.of(member));

        final var response = this.service
                .updateFamilyMember(FamilyMemberUpdateRequest.builder().clientId(CLIENT_ID).id(MEMBER_ID).firstName("Grace").build());

        verify(this.clients).findOneInUserScope(CLIENT_ID, false);
        verify(member).setFirstName("Grace");
        verify(this.members).saveAndFlush(member);
        assertThat(response.getResourceId()).isEqualTo(MEMBER_ID);
    }
}
