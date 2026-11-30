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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TransactionBatchReferenceGeneratorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 26);

    @Test
    void referenceIsCodeThenDayThenSequence() {
        final String reference = new TransactionBatchReferenceGenerator().next("1002639", DAY, 7);
        assertEquals("10026392606260007", reference);
    }

    @Test
    void nextUnusedKeepsTheStartSequenceWhenFree() {
        final String reference = new TransactionBatchReferenceGenerator().nextUnused("TB12", DAY, 3, Set.of("TB122606260001")::contains);
        assertEquals("TB122606260003", reference);
    }

    @Test
    void nextUnusedSkipsReferencesStillInTheBatchAfterADelete() {
        // Lines 0001..0003 were added, 0001 deleted: two lines remain, so counting suggests 0003, which is taken.
        final Set<String> remaining = Set.of("TB122606260002", "TB122606260003");
        final String reference = new TransactionBatchReferenceGenerator().nextUnused("TB12", DAY, 3, remaining::contains);
        assertEquals("TB122606260004", reference);
    }
}
