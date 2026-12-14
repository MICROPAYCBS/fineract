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
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.accounting.journalentry.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.journalentry.data.AccountingBridgeDataDTO;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.portfolio.client.contract.ClientJournalEntryWriteService;

public interface JournalEntryWritePlatformService extends ClientJournalEntryWriteService {

    CommandProcessingResult createJournalEntry(JsonCommand command);

    CommandProcessingResult revertJournalEntry(JsonCommand command);

    default CommandProcessingResult updateJournalEntryNarration(JsonCommand command) {
        throw new UnsupportedOperationException("Provided by the Micropay service module");
    }

    default CommandProcessingResult updateJournalEntryLineNarration(JsonCommand command) {
        throw new UnsupportedOperationException("Provided by the Micropay service module");
    }

    default CommandProcessingResult updateJournalEntryLineNarrations(JsonCommand command) {
        throw new UnsupportedOperationException("Provided by the Micropay service module");
    }

    void createJournalEntriesForLoan(AccountingBridgeDataDTO accountingBridgeData);

    void createJournalEntriesForSavings(Map<String, Object> accountingBridgeData);

    CommandProcessingResult defineOpeningBalance(JsonCommand command);

    void createJournalEntryForReversedLoanTransaction(LocalDate transactionDate, String loanTransactionId, Long officeId);

    void createJournalEntriesForShares(Map<String, Object> accountingBridgeData);

    void revertShareAccountJournalEntries(List<Long> transactionId, LocalDate transactionDate);

    void createJournalEntriesForLoanTransaction(AccountingBridgeDataDTO accountingBridgeDataDTO, boolean isLoanToLoanTransfer);
}
