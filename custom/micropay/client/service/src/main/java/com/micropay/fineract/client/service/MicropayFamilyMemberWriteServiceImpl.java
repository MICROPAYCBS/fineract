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

import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.portfolio.client.data.FamilyMemberCreateRequest;
import org.apache.fineract.portfolio.client.data.FamilyMemberCreateResponse;
import org.apache.fineract.portfolio.client.data.FamilyMemberDeleteRequest;
import org.apache.fineract.portfolio.client.data.FamilyMemberDeleteResponse;
import org.apache.fineract.portfolio.client.data.FamilyMemberUpdateRequest;
import org.apache.fineract.portfolio.client.data.FamilyMemberUpdateResponse;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembersRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.mapper.FamilyMemberCreateRequestMapper;
import org.apache.fineract.portfolio.client.service.FamilyMemberWriteServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Upstream's family member changes, limited to clients of the user's own offices, as a client update is. Being allowed
 * to view other branches' clients does not allow changing their family members.
 */
@Service
public class MicropayFamilyMemberWriteServiceImpl extends FamilyMemberWriteServiceImpl {

    private final ClientRepositoryWrapper clientRepositoryWrapper;

    public MicropayFamilyMemberWriteServiceImpl(final ClientRepositoryWrapper clientRepositoryWrapper,
            final ClientFamilyMembersRepository clientFamilyRepository, final CodeValueRepository codeValueRepository,
            final FamilyMemberCreateRequestMapper familyMemberCreateRequestMapper) {
        super(clientRepositoryWrapper, clientFamilyRepository, codeValueRepository, familyMemberCreateRequestMapper);
        this.clientRepositoryWrapper = clientRepositoryWrapper;
    }

    @Override
    @Transactional
    public FamilyMemberCreateResponse createFamilyMember(final FamilyMemberCreateRequest request) {
        requireClientInUserScope(request.getClientId());
        return super.createFamilyMember(request);
    }

    @Override
    @Transactional
    public FamilyMemberUpdateResponse updateFamilyMember(final FamilyMemberUpdateRequest request) {
        requireClientInUserScope(request.getClientId());
        return super.updateFamilyMember(request);
    }

    @Override
    @Transactional
    public FamilyMemberDeleteResponse deleteFamilyMember(final FamilyMemberDeleteRequest request) {
        requireClientInUserScope(request.getClientId());
        return super.deleteFamilyMember(request);
    }

    private void requireClientInUserScope(final Long clientId) {
        this.clientRepositoryWrapper.findOneInUserScope(clientId, false);
    }
}
