/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.blacklist.data.BlacklistCategoryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistCheckData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.exception.BlacklistCategoryNotFoundException;
import org.apache.fineract.fraud.blacklist.exception.BlacklistEntryNotFoundException;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository.BlacklistFilter;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository.IdentifierHolder;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository.PageResult;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BlacklistReadService {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 1000;

    private final BlacklistRepository repository;

    public List<BlacklistEntryData> retrieveClientEntries(Long clientId) {
        if (repository.findClientDisplayName(clientId).isEmpty()) {
            throw new ClientNotFoundException(clientId);
        }
        return repository.findByClient(clientId, DateUtils.getBusinessLocalDate());
    }

    public BlacklistEntryData retrieveEntry(Long clientId, Long entryId) {
        return repository.findById(entryId, DateUtils.getBusinessLocalDate()).filter(e -> e.getClientId().equals(clientId))
                .orElseThrow(() -> new BlacklistEntryNotFoundException(clientId, entryId));
    }

    public PageResult retrieveEntries(BlacklistFilter filter) {
        return repository.find(filter, DateUtils.getBusinessLocalDate());
    }

    public static int limit(Integer requested) {
        if (requested == null || requested <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(requested, MAX_LIMIT);
    }

    public static int offset(Integer requested) {
        return requested == null || requested < 0 ? 0 : requested;
    }

    public List<BlacklistCategoryData> retrieveCategories() {
        return repository.findCategories();
    }

    public BlacklistCategoryData retrieveCategory(Long categoryId) {
        return repository.findCategory(categoryId).orElseThrow(() -> new BlacklistCategoryNotFoundException(categoryId));
    }

    /**
     * Existing customers holding this identification number who have a blacklist entry in force, for the check before a
     * new customer is created.
     */
    public BlacklistCheckData check(String identifier) {
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final List<BlacklistCheckData.Match> matches = new ArrayList<>();
        boolean blocks = false;
        if (identifier != null && !identifier.isBlank()) {
            for (IdentifierHolder holder : repository.findIdentifierHolders(identifier)) {
                final List<BlacklistEntryData> entries = repository.findInForceByClient(holder.clientId(), today);
                if (entries.isEmpty()) {
                    continue;
                }
                blocks = blocks || entries.stream().anyMatch(BlacklistEntryData::isBlockAccountOpening);
                matches.add(new BlacklistCheckData.Match(holder.clientId(), holder.clientName(), holder.accountNo(), holder.documentType(),
                        entries));
            }
        }
        return new BlacklistCheckData(identifier == null ? null : identifier.trim(), blocks, matches);
    }
}
