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
package org.apache.fineract.integrationtests.transactionbatch;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import java.util.Map;
import org.apache.fineract.client.feign.services.TransactionBatchesApi;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.ActOnTransactionBatchQueryParams;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.RetrieveTransactionBatchQueryParams;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.SearchTransactionBatchAccountsQueryParams;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.SearchTransactionBatchesQueryParams;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostTransactionBatchesRequest;
import org.apache.fineract.client.models.TransactionBatchData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.junit.jupiter.api.Test;

/**
 * Header, search and an empty submit. An empty batch is refused before any maker-checker decision.
 */
public class TransactionBatchIntegrationTest extends FeignIntegrationTest {

    private TransactionBatchesApi batches() {
        return fineractClient().create(TransactionBatchesApi.class);
    }

    @Test
    void createSearchAndRejectAnEmptySubmit() {
        final Long batchId = ok(() -> batches().createTransactionBatch(
                new PostTransactionBatchesRequest().description("Petty cash").recurring(false).locale("en").dateFormat("yyyy-MM-dd")))
                .getResourceId();

        final TransactionBatchData one = ok(() -> batches().retrieveTransactionBatch(batchId, new RetrieveTransactionBatchQueryParams()));
        assertThat(one.getStatus()).isEqualTo("INACTIVE");
        assertThat(one.getCode()).startsWith("100");

        final CallFailedRuntimeException search = fail(() -> batches()
                .searchTransactionBatches(new SearchTransactionBatchesQueryParams().fromDate("2026-12-31").toDate("2026-01-01")));
        assertThat(search.getStatus()).isEqualTo(400);

        final CallFailedRuntimeException submit = fail(
                () -> batches().actOnTransactionBatch(batchId, Map.of(), new ActOnTransactionBatchQueryParams().command("submit")));
        assertThat(submit.getStatus()).isEqualTo(403);
        assertThat(submit.getResponseBody()).contains("at least one line");
    }

    @Test
    void templateAndSettingsAreReadable() {
        assertThat(ok(() -> batches().retrieveTransactionBatchTemplate())).isNotNull();
        assertThat(ok(() -> batches().retrieveTransactionBatchSettings())).isNotNull();
        assertThat(ok(() -> batches().searchTransactionBatchAccounts(new SearchTransactionBatchAccountsQueryParams().search("0"))))
                .isNotNull();
    }
}
