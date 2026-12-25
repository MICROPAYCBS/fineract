/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. Licensed under the Apache License, Version 2.0.
 */
package org.apache.fineract.transactionbatch.service;

import static org.apache.fineract.transactionbatch.api.TransactionBatchApiConstants.MODULE_ENABLED_PROPERTY;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.dataqueries.service.CleanupService;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchRepository;
import org.apache.fineract.transactionbatch.domain.TransactionBatchStatus;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A rejected SUBMIT leaves the batch Rejected. The hold itself never stored SUBMITTED. */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TransactionBatchRejectionCleanupService implements CleanupService {

    private final TransactionBatchRepository batchRepository;

    /** Rejecting a command runs without a transaction, so the change needs its own to be saved. */
    @Override
    @Transactional
    public void cleanup(final CommandSource commandSource) {
        if (!"TRANSACTIONBATCH".equals(commandSource.getEntityName()) || !"SUBMIT".equals(commandSource.getActionName())) {
            return;
        }
        if (commandSource.getResourceId() == null) {
            return;
        }
        this.batchRepository.findById(commandSource.getResourceId()).ifPresent(batch -> reject(batch, commandSource));
    }

    private void reject(final TransactionBatch batch, final CommandSource commandSource) {
        if (!batch.isInactive()) {
            return;
        }
        batch.setStatus(TransactionBatchStatus.REJECTED.getValue());
        batch.setSubmittedBy(commandSource.getMaker() == null ? null : commandSource.getMaker().getId());
        batch.setSubmittedOn(DateUtils.getBusinessLocalDate());
        batch.setDecidedBy(commandSource.getChecker() == null ? null : commandSource.getChecker().getId());
        batch.setDecidedOn(DateUtils.getBusinessLocalDate());
    }
}
