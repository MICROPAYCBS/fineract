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
