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
package org.apache.fineract.transactionbatch.data;

import java.time.LocalDate;
import java.util.List;

public record TransactionBatchData(Long id, String code, String description, Long officeId, String officeName, boolean recurring,
        LocalDate effectiveDate, Integer frequencyNumber, String frequencyUnit, LocalDate nextPostingDate, LocalDate expiryDate,
        String status, Long pendingCommandId, Long submittedBy, LocalDate submittedOn, Long decidedBy, LocalDate decidedOn, Long postedBy,
        LocalDate postedOn, Long copiedFromBatchId, Long createdBy, String createdByUsername, String createdOn, Long lastModifiedBy,
        String lastModifiedOn, List<TransactionBatchItemData> items, List<TransactionBatchSummaryData> summary) {
}
