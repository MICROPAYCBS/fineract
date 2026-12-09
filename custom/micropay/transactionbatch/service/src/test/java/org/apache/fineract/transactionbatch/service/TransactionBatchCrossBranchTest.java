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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TransactionBatchCrossBranchTest {

    @Test
    void sameBranchIsNotCrossBranch() {
        assertFalse(TransactionBatchReadPlatformService.isCrossBranch(2L, 2L));
    }

    @Test
    void anyOtherBranchIsCrossBranchSubBranchesIncluded() {
        assertTrue(TransactionBatchReadPlatformService.isCrossBranch(1L, 2L));
        assertTrue(TransactionBatchReadPlatformService.isCrossBranch(2L, 3L));
    }

    @Test
    void unknownBranchIsNotCrossBranch() {
        assertFalse(TransactionBatchReadPlatformService.isCrossBranch(null, 1L));
        assertFalse(TransactionBatchReadPlatformService.isCrossBranch(1L, null));
    }
}
