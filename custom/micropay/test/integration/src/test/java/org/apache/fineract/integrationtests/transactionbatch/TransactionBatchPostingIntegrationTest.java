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

import static org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders.defaultSavingsProduct;
import static org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders.withCashBasedAccounting;

import com.google.gson.Gson;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.services.TransactionBatchesApi;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.ActOnTransactionBatchQueryParams;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.RepairTransactionBatchItemPostingQueryParams;
import org.apache.fineract.client.feign.services.TransactionBatchesApi.RetrieveTransactionBatchQueryParams;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostTransactionBatchesRequest;
import org.apache.fineract.client.models.TransactionBatchCurrencySettingData;
import org.apache.fineract.client.models.TransactionBatchItemData;
import org.apache.fineract.client.models.TransactionBatchSettingsData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Posts a one-off batch through the "Transaction Batch Posting" job (UC-13) and repairs the line that failed (UC-12).
 * <p>
 * The batch balances in USD on one value date. A GL debit and a customer credit post. A customer debit on an empty
 * savings account fails when the job posts it, so it goes to suspense and the batch ends Partially Posted. Once the
 * account is funded, repairing that line posts it against suspense and the batch becomes Posted. The clearing account
 * nets to zero after the run, and so does the suspense account after the repair (design 5.4).
 * <p>
 * The batch settings are global, so the test puts back the ones it found. It extends {@code FeignIntegrationTest}, not
 * {@code FeignSavingsTestBase}: that base's lifecycle extension calls internal endpoints the Micropay server does not
 * expose.
 */
public class TransactionBatchPostingIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final String DATE = "2026-12-15";
    /** The same date in the format the upstream savings and client helpers expect. */
    private static final String HELPER_DATE = "15 December 2026";
    private static final String JOB = "TXN_BTCH";
    private static final Gson GSON = new Gson();

    private TransactionBatchesApi batches() {
        return fineractClient().create(TransactionBatchesApi.class);
    }

    @Test
    void postsABalancedBatchSuspendsTheShortLineAndRepairsIt() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
        final FeignAccountHelper gl = new FeignAccountHelper(fineractClient());
        final long clearingGl = gl.createAssetAccount("TB_CLEARING").getAccountID();
        final long suspenseGl = gl.createAssetAccount("TB_SUSPENSE").getAccountID();
        final long expenseGl = gl.createExpenseAccount("TB_EXPENSE").getAccountID();
        final long incomeGl = gl.createIncomeAccount("TB_INCOME").getAccountID();

        final TransactionBatchSettingsData original = ok(() -> batches().retrieveTransactionBatchSettings());
        try {
            useSettings(original, clearingGl, suspenseGl);
            new FeignBusinessDateHelper(fineractClient()).runAt(DATE, "yyyy-MM-dd",
                    () -> postAndRepair(gl, clearingGl, suspenseGl, expenseGl, incomeGl));
        } finally {
            ok(() -> batches().updateTransactionBatchSettings(settingsJson(original, original.getCurrencies())));
        }
    }

    private void postAndRepair(final FeignAccountHelper gl, final long clearingGl, final long suspenseGl, final long expenseGl,
            final long incomeGl) {
        final FeignSavingsHelper savings = new FeignSavingsHelper(fineractClient());
        final Long productId = new FeignSavingsProductHelper(fineractClient())
                .createSavingsProduct(withCashBasedAccounting(defaultSavingsProduct(), gl.createAssetAccount(), gl.createLiabilityAccount(),
                        gl.createIncomeAccount(), gl.createExpenseAccount()))
                .getResourceId();
        final Long creditedAccount = savings.createApproveActivateSavings(createClient(), productId, HELPER_DATE);
        final Long shortAccount = savings.createApproveActivateSavings(createClient(), productId, HELPER_DATE);

        final Long batchId = ok(() -> batches().createTransactionBatch(new PostTransactionBatchesRequest()
                .description("Posting IT " + System.nanoTime()).recurring(false).locale("en").dateFormat("yyyy-MM-dd"))).getResourceId();
        final long glDebit = addLine(batchId, glLine(expenseGl, "DEBIT", "100"));
        final long customerCredit = addLine(batchId, customerLine(creditedAccount, "CREDIT", "100"));
        final long shortDebit = addLine(batchId, customerLine(shortAccount, "DEBIT", "40"));
        final long glCredit = addLine(batchId, glLine(incomeGl, "CREDIT", "40"));

        ok(() -> batches().actOnTransactionBatch(batchId, Map.of(), new ActOnTransactionBatchQueryParams().command("submit")));
        assertThat(status(batchId)).isEqualTo("ACTIVE");

        SchedulerJobHelper.executeAndAwaitJobByShortName(JOB);

        assertThat(status(batchId)).isEqualTo("PARTIALLY_POSTED");
        final Map<Long, TransactionBatchItemData> items = items(batchId);
        assertThat(items.get(glDebit).getStatus()).isEqualTo("POSTED");
        assertThat(items.get(customerCredit).getStatus()).isEqualTo("POSTED");
        assertThat(items.get(glCredit).getStatus()).isEqualTo("POSTED");
        final TransactionBatchItemData suspended = items.get(shortDebit);
        assertThat(suspended.getStatus()).isEqualTo("SUSPENDED");
        assertThat(suspended.getError()).isNotBlank();
        assertThat(suspended.getRepairPostingId()).isNotNull();

        // GL debit: Dr expense / Cr clearing, in the batch's own transaction id
        Assertions.assertThat(entries("TB-" + batchId + "-1-" + glDebit)).containsExactlyInAnyOrder(entry(expenseGl, "DEBIT", "100"),
                entry(clearingGl, "CREDIT", "100"));
        // failed customer debit: Dr suspense / Cr clearing
        Assertions.assertThat(entries("TBS-" + batchId + "-1-" + shortDebit)).containsExactlyInAnyOrder(entry(suspenseGl, "DEBIT", "40"),
                entry(clearingGl, "CREDIT", "40"));
        assertThat(net(clearingGl)).isEqualByComparingTo("0");
        assertThat(net(suspenseGl)).isEqualByComparingTo("40");
        assertThat(balance(creditedAccount)).isEqualByComparingTo("100");
        assertThat(balance(shortAccount)).isEqualByComparingTo("0");

        new FeignSavingsTransactionHelper(fineractClient()).deposit(shortAccount, "40", HELPER_DATE);
        ok(() -> batches().repairTransactionBatchItemPosting(batchId, shortDebit, suspended.getRepairPostingId(), "{}",
                new RepairTransactionBatchItemPostingQueryParams().command("repair")));

        assertThat(status(batchId)).isEqualTo("POSTED");
        assertThat(items(batchId).get(shortDebit).getStatus()).isEqualTo("POSTED");
        assertThat(balance(shortAccount)).isEqualByComparingTo("0");
        assertThat(net(suspenseGl)).isEqualByComparingTo("0");
        assertThat(net(clearingGl)).isEqualByComparingTo("0");
    }

    // ---- batch ----

    private long addLine(final Long batchId, final Map<String, Object> line) {
        final Long itemId = ok(() -> batches().addTransactionBatchItem(batchId, GSON.toJson(line))).getResourceId();
        assertThat(itemId).as("add line returns the new line's id").isNotNull();
        assertThat(items(batchId).get(itemId).getReference()).isEqualTo(line.get("reference"));
        return itemId;
    }

    private static Map<String, Object> line(final String accountType, final String side, final String amount) {
        final Map<String, Object> line = new LinkedHashMap<>();
        line.put("accountType", accountType);
        line.put("side", side);
        line.put("currencyCode", CURRENCY);
        line.put("amount", amount);
        line.put("narrative", "Posting IT " + side.toLowerCase() + " " + amount);
        line.put("reference", "IT-" + side + "-" + amount);
        line.put("valueDate", DATE);
        line.put("dateFormat", "yyyy-MM-dd");
        line.put("locale", "en");
        return line;
    }

    private static Map<String, Object> glLine(final long glAccountId, final String side, final String amount) {
        final Map<String, Object> line = line("GL", side, amount);
        line.put("glAccountId", glAccountId);
        return line;
    }

    private static Map<String, Object> customerLine(final long savingsAccountId, final String side, final String amount) {
        final Map<String, Object> line = line("CUSTOMER", side, amount);
        line.put("savingsAccountId", savingsAccountId);
        return line;
    }

    /** A client in head office, with the identifier and contacts Micropay requires to onboard a person. */
    private static Long createClient() {
        return MicropayClientHelper.createClient(new PostClientsRequest().officeId(1L).legalFormId(1L)
                .firstname(Utils.randomFirstNameGenerator()).lastname(Utils.randomLastNameGenerator()).active(true)
                .activationDate(HELPER_DATE).dateFormat("dd MMMM yyyy").locale("en")).getClientId();
    }

    private String status(final Long batchId) {
        return ok(() -> batches().retrieveTransactionBatch(batchId, new RetrieveTransactionBatchQueryParams())).getStatus();
    }

    private Map<Long, TransactionBatchItemData> items(final Long batchId) {
        final Map<Long, TransactionBatchItemData> byId = new LinkedHashMap<>();
        ok(() -> batches().retrieveTransactionBatchItems(batchId)).forEach(item -> byId.put(item.getId(), item));
        return byId;
    }

    // ---- settings ----

    private void useSettings(final TransactionBatchSettingsData original, final long clearingGl, final long suspenseGl) {
        final List<TransactionBatchCurrencySettingData> currencies = new ArrayList<>();
        if (original.getCurrencies() != null) {
            original.getCurrencies().stream().filter(row -> !CURRENCY.equals(row.getCurrencyCode())).forEach(currencies::add);
        }
        currencies.add(new TransactionBatchCurrencySettingData().currencyCode(CURRENCY).clearingGlAccountId(clearingGl)
                .suspenseGlAccountId(suspenseGl));
        ok(() -> batches().updateTransactionBatchSettings(settingsJson(original, currencies)));
    }

    private static String settingsJson(final TransactionBatchSettingsData original, final List<TransactionBatchCurrencySettingData> rows) {
        final List<Map<String, Object>> currencies = new ArrayList<>();
        if (rows != null) {
            rows.forEach(row -> currencies.add(Map.of("currencyCode", row.getCurrencyCode(), "clearingGlAccountId",
                    row.getClearingGlAccountId(), "suspenseGlAccountId", row.getSuspenseGlAccountId())));
        }
        return GSON.toJson(
                Map.of("codePrefix", original.getCodePrefix(), "importRowCap", original.getImportRowCap(), "currencies", currencies));
    }

    // ---- ledger ----

    private record Entry(long glAccountId, String type, BigDecimal amount) {

        @Override
        public boolean equals(final Object other) {
            return other instanceof Entry that && this.glAccountId == that.glAccountId && this.type.equals(that.type)
                    && this.amount.compareTo(that.amount) == 0;
        }

        @Override
        public int hashCode() {
            return Long.hashCode(this.glAccountId) * 31 + this.type.hashCode();
        }
    }

    private static Entry entry(final long glAccountId, final String type, final String amount) {
        return new Entry(glAccountId, type, new BigDecimal(amount));
    }

    private List<Entry> entries(final String transactionId) {
        return ok(() -> fineractClient().journalEntries().retrieveAllJournalEntries(Map.of("transactionId", transactionId))).getPageItems()
                .stream().map(TransactionBatchPostingIntegrationTest::toEntry).toList();
    }

    /** Debits minus credits over every entry on the account. */
    private BigDecimal net(final long glAccountId) {
        return ok(() -> fineractClient().journalEntries().retrieveAllJournalEntries(Map.of("glAccountId", glAccountId, "limit", -1)))
                .getPageItems().stream().map(TransactionBatchPostingIntegrationTest::toEntry)
                .map(e -> "DEBIT".equals(e.type()) ? e.amount() : e.amount().negate()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Entry toEntry(final JournalEntryTransactionItem item) {
        return new Entry(item.getGlAccountId(), item.getEntryType().getValue().toUpperCase(), BigDecimal.valueOf(item.getAmount()));
    }

    private BigDecimal balance(final Long savingsId) {
        return new FeignSavingsHelper(fineractClient()).getSavingsDetails(savingsId).getSummary().getAccountBalance();
    }
}
