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
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Branch checks for one line, run when it is saved or imported and again for every line at submit and approval: the
 * current user may use the line's branch, and a line outside the batch's branch has an inter-branch clearing account,
 * so it does not fail into suspense at posting.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TransactionBatchBranchRules {

    private final TransactionBatchAccess access;
    private final TransactionBatchAccountRules accountRules;
    private final TransactionBatchJournalPoster journalPoster;

    public void requireLineBranch(final TransactionBatch batch, final TransactionBatchItem item) {
        final Long officeId = this.accountRules.postingOfficeId(batch, item);
        this.access.assertLineBranchAllowed(officeId);
        if (!officeId.equals(batch.getOfficeId())) {
            this.journalPoster.interBranchClearingAccountId(batch.getOfficeId(), officeId, item.getCurrencyCode());
        }
    }
}
