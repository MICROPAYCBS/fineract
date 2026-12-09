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
package org.apache.fineract.transactionbatch.data;

/**
 * A customer account a batch line can use. {@code officeId}/{@code officeName} are the holder's branch, where the
 * line's customer entry posts. {@code crossBranch} is set only when the search names a batch: true when that branch is
 * not the batch's branch, so the line is bridged through inter-branch clearing.
 */
public record TransactionBatchAccountData(Long id, String accountNo, String clientName, String currencyCode, Long officeId,
        String officeName, Boolean crossBranch) {
}
