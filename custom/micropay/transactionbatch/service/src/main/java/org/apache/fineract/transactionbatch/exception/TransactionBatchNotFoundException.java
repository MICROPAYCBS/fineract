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
package org.apache.fineract.transactionbatch.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class TransactionBatchNotFoundException extends AbstractPlatformResourceNotFoundException {

    public TransactionBatchNotFoundException(final Long id) {
        super("error.msg.transactionbatch.not.found", "Transaction batch with id " + id + " does not exist", id);
    }

    public static TransactionBatchNotFoundException item(final Long itemId) {
        return new TransactionBatchNotFoundException("error.msg.transactionbatch.item.not.found",
                "Transaction batch item with id " + itemId + " does not exist", itemId);
    }

    public static TransactionBatchNotFoundException posting(final Long postingId) {
        return new TransactionBatchNotFoundException("error.msg.transactionbatch.posting.not.found",
                "Transaction batch posting with id " + postingId + " does not exist", postingId);
    }

    private TransactionBatchNotFoundException(final String code, final String message, final Long id) {
        super(code, message, id);
    }
}
