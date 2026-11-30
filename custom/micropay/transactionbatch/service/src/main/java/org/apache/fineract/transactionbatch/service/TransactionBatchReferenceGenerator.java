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

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * Reference format from design Q4: {@code {batch code}{yyMMdd}{sequence}}. Kept in one class so the format can change.
 */
@Component
public class TransactionBatchReferenceGenerator {

    public String next(final String batchCode, final LocalDate date, final int sequence) {
        final String day = date.format(DateTimeFormatter.ofPattern("yyMMdd"));
        return batchCode + day + String.format("%04d", sequence);
    }

    /**
     * First reference from {@code startSequence} upwards that {@code taken} does not claim. Counting lines alone
     * repeats a reference after a line is deleted (three lines, delete the first, add one: the count gives sequence 3
     * again).
     */
    public String nextUnused(final String batchCode, final LocalDate date, final int startSequence, final Predicate<String> taken) {
        int sequence = Math.max(1, startSequence);
        String reference = next(batchCode, date, sequence);
        while (taken.test(reference)) {
            sequence++;
            reference = next(batchCode, date, sequence);
        }
        return reference;
    }
}
