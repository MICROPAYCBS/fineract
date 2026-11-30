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

/**
 * A customer account a batch line can use. {@code officeId}/{@code officeName} are the holder's branch, where the
 * line's customer entry posts. {@code crossBranch} is set only when the search names a batch: true when that branch is
 * not the batch's branch, so the line is bridged through inter-branch clearing.
 */
public record TransactionBatchAccountData(Long id, String accountNo, String clientName, String currencyCode, Long officeId,
        String officeName, Boolean crossBranch) {
}
