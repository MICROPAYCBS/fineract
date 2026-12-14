/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessReadServiceImpl;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.data.OfficeCreateRequest;
import org.apache.fineract.organisation.office.data.OfficeCreateResponse;
import org.apache.fineract.organisation.office.data.OfficeUpdateRequest;
import org.apache.fineract.organisation.office.data.OfficeUpdateResponse;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.office.service.OfficeExtensionWritePlatformService;
import org.apache.fineract.organisation.office.service.OfficeWriteService;
import org.apache.fineract.organisation.office.service.OfficeWriteServiceImpl;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Micropay's office write service, in place of upstream's {@link OfficeWriteServiceImpl}: upstream's create and update,
 * then the office's branch profile (the request's "branchProfile" object, kept in m_office_extension).
 * <p>
 * Upstream's service is built here, not injected, so its cache evictions are repeated on these methods.
 */
@Service
public class MicropayOfficeWriteServiceImpl implements OfficeWriteService {

    @Getter
    private final PlatformSecurityContext context;
    private final OfficeWriteService delegate;
    private final OfficeExtensionWritePlatformService officeExtensionWritePlatformService;

    public MicropayOfficeWriteServiceImpl(final PlatformSecurityContext context, final OfficeRepositoryWrapper officeRepositoryWrapper,
            final OfficeExtensionWritePlatformService officeExtensionWritePlatformService) {
        this.context = context;
        this.delegate = new OfficeWriteServiceImpl(context, officeRepositoryWrapper);
        this.officeExtensionWritePlatformService = officeExtensionWritePlatformService;
    }

    @Transactional
    @Override
    @Caching(evict = {
            @CacheEvict(value = "offices", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#root.target.context.authenticatedUser().getOffice().getHierarchy()+'of')"),
            @CacheEvict(value = "officesForDropdown", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#root.target.context.authenticatedUser().getOffice().getHierarchy()+'ofd')"),
            @CacheEvict(value = FineractEntityAccessReadServiceImpl.OFFICE_ENTITY_ACCESS_CACHE_NAME, allEntries = true) })
    public OfficeCreateResponse createOffice(final OfficeCreateRequest request) {
        final OfficeCreateResponse response = this.delegate.createOffice(request);
        this.officeExtensionWritePlatformService.saveOrUpdate(response.getOfficeId(), request.getBranchProfile());
        return response;
    }

    @Transactional
    @Override
    @Caching(evict = {
            @CacheEvict(value = "offices", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#root.target.context.authenticatedUser().getOffice().getHierarchy()+'of')"),
            @CacheEvict(value = "officesForDropdown", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#root.target.context.authenticatedUser().getOffice().getHierarchy()+'ofd')"),
            @CacheEvict(value = "officesById", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#request.id)", condition = "#request.id != null"),
            @CacheEvict(value = FineractEntityAccessReadServiceImpl.OFFICE_ENTITY_ACCESS_CACHE_NAME, allEntries = true) })
    public OfficeUpdateResponse updateOffice(final OfficeUpdateRequest request) {
        final OfficeUpdateResponse response = this.delegate.updateOffice(request);
        final Map<String, Object> branchProfileChanges = this.officeExtensionWritePlatformService.saveOrUpdate(response.getOfficeId(),
                request.getBranchProfile());
        if (!branchProfileChanges.isEmpty()) {
            final Map<String, Object> changes = response.getChanges() == null ? new HashMap<>() : new HashMap<>(response.getChanges());
            changes.putAll(branchProfileChanges);
            response.setChanges(changes);
        }
        return response;
    }
}
