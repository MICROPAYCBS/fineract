/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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

/** A rejected SUBMIT leaves the batch Rejected. The hold itself never stored SUBMITTED. */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TransactionBatchRejectionCleanupService implements CleanupService {

    private final TransactionBatchRepository batchRepository;

    @Override
    public void cleanup(final CommandSource commandSource) {
        if (!"TRANSACTIONBATCH".equals(commandSource.getEntityName()) || !"SUBMIT".equals(commandSource.getActionName())) {
            return;
        }
        if (commandSource.getResourceId() == null) {
            return;
        }
        this.batchRepository.findById(commandSource.getResourceId()).ifPresent(this::reject);
    }

    private void reject(final TransactionBatch batch) {
        if (!batch.isInactive()) {
            return;
        }
        batch.setStatus(TransactionBatchStatus.REJECTED.getValue());
        batch.setDecidedOn(DateUtils.getBusinessLocalDate());
        if (batch.getSubmittedOn() == null) {
            batch.setSubmittedOn(DateUtils.getBusinessLocalDate());
        }
    }
}
