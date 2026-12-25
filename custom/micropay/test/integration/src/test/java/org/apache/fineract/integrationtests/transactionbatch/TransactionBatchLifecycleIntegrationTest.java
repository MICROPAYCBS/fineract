/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.transactionbatch;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.util.List;
import java.util.stream.StreamSupport;
import org.apache.fineract.client.feign.services.TransactionBatchesApi;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutPermissionsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Approval of a batch, batches that take more than one day to post, and deleting a batch that was copied. */
public class TransactionBatchLifecycleIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String MAKER_CHECKER = "maker-checker";
    private static final String SUBMIT = "SUBMIT_TRANSACTIONBATCH";
    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"";
    private static final String SETTINGS = "/transactionbatches/settings";

    private JsonObject settingsBefore;
    private long expense;
    private long income;

    @BeforeAll
    void configureUsd() {
        MicropayCurrencyHelper.ensureSelected("USD");
        final FeignAccountHelper accounts = new FeignAccountHelper(fineractClient());
        final long clearing = accounts.createAssetAccount("TBL_CLEARING").getAccountID();
        final long suspense = accounts.createAssetAccount("TBL_SUSPENSE").getAccountID();
        expense = accounts.createExpenseAccount("TBL_EXPENSE").getAccountID();
        income = accounts.createIncomeAccount("TBL_INCOME").getAccountID();
        settingsBefore = json(FeignRawHttpHelper.get(SETTINGS));
        final JsonObject usd = new JsonObject();
        usd.addProperty("currencyCode", "USD");
        usd.addProperty("clearingGlAccountId", clearing);
        usd.addProperty("suspenseGlAccountId", suspense);
        final JsonArray currencies = new JsonArray();
        settingsBefore.getAsJsonArray("currencies").forEach(row -> {
            if (!"USD".equals(row.getAsJsonObject().get("currencyCode").getAsString())) {
                currencies.add(row);
            }
        });
        currencies.add(usd);
        final JsonObject changed = settingsBefore.deepCopy();
        changed.add("currencies", currencies);
        FeignRawHttpHelper.put(SETTINGS, changed.toString());
    }

    @AfterAll
    void restoreSettings() {
        FeignRawHttpHelper.put(SETTINGS, settingsBefore.toString());
    }

    @Test
    void aLineDatedTomorrowPostsTomorrowAndTodaysLinesPostOnce() {
        final FeignBusinessDateHelper days = new FeignBusinessDateHelper(fineractClient());
        days.runAt("2026-12-15", () -> {
            final long batch = batch("\"recurring\": false");
            balanced(batch, 10, "2026-12-15");
            balanced(batch, 7, "2026-12-16");
            submit(batch);

            SchedulerJobHelper.executeAndAwaitJobByShortName("TXN_BTCH");
            Assertions.assertThat(status(batch)).isEqualTo("ACTIVE");
            Assertions.assertThat(posted(batch)).containsExactlyInAnyOrder("2026-12-15 10");

            days.updateBusinessDate("BUSINESS_DATE", "2026-12-16");
            SchedulerJobHelper.executeAndAwaitJobByShortName("TXN_BTCH");
            Assertions.assertThat(status(batch)).isEqualTo("POSTED");
            Assertions.assertThat(posted(batch)).containsExactlyInAnyOrder("2026-12-15 10", "2026-12-16 7");
        });
    }

    @Test
    void aMonthEndBatchStaysAtTheEndOfTheMonth() {
        new FeignBusinessDateHelper(fineractClient()).runAt("2026-04-05", () -> {
            final long batch = batch("\"recurring\": true, \"frequencyNumber\": 1, \"frequencyUnit\": \"MONTHS\", "
                    + "\"nextPostingDate\": \"2026-01-31\", \"expiryDate\": \"2026-04-15\"");
            balanced(batch, 5, "2026-01-31");
            submit(batch);

            SchedulerJobHelper.executeAndAwaitJobByShortName("TXN_BTCH");

            Assertions.assertThat(posted(batch)).containsExactlyInAnyOrder("2026-01-31 5", "2026-02-28 5", "2026-03-31 5");
            Assertions.assertThat(status(batch)).isEqualTo("POSTED");
        });
    }

    @Test
    void aSubmittedBatchIsDecidedByTheChecker() {
        final String maker = user("CREATE_TRANSACTIONBATCH", "CREATE_TRANSACTIONBATCHITEM", SUBMIT);
        final String checker = user(SUBMIT + "_CHECKER");
        final Boolean before = ok(() -> fineractClient().globalConfiguration().retrieveOneByName(MAKER_CHECKER)).getEnabled();
        makerChecker(true, true);
        try {
            final long approved = batch("\"recurring\": false");
            balanced(approved, 10, "2026-01-15");
            decide(approved, "approve", maker, checker);
            Assertions.assertThat(status(approved)).isEqualTo("ACTIVE");

            final long rejected = batch("\"recurring\": false");
            balanced(rejected, 10, "2026-01-15");
            decide(rejected, "reject", maker, checker);
            Assertions.assertThat(status(rejected)).isEqualTo("REJECTED");
            Assertions.assertThat(read(rejected).get("decidedBy").getAsLong()).isNotEqualTo(read(rejected).get("submittedBy").getAsLong());
        } finally {
            makerChecker(before, false);
        }
        // leaves no batch for the job of another test
        SchedulerJobHelper.executeAndAwaitJobByShortName("TXN_BTCH");
    }

    @Test
    void aBatchThatWasCopiedCanBeDeleted() {
        final long source = batch("\"recurring\": false");
        final long copy = id(FeignRawHttpHelper.post("/transactionbatches/" + source + "?command=copy", "{}"));

        ok(() -> fineractClient().create(TransactionBatchesApi.class).deleteTransactionBatch(source));

        Assertions.assertThat(status(copy)).isEqualTo("INACTIVE");
        Assertions.assertThat(read(copy).has("copiedFromBatchId")).isFalse();
    }

    private void decide(final long batch, final String decision, final String maker, final String checker) {
        FeignRawHttpHelper.post("/transactionbatches/" + batch + "?command=submit", "{}", maker, PASSWORD);
        Assertions.assertThat(status(batch)).isEqualTo("SUBMITTED");
        FeignRawHttpHelper.post("/makercheckers/" + read(batch).get("pendingCommandId").getAsLong() + "?command=" + decision, "{}", checker,
                PASSWORD);
    }

    private long batch(final String schedule) {
        return id(FeignRawHttpHelper.post("/transactionbatches",
                "{\"description\": \"" + Utils.uniqueRandomStringGenerator("Lifecycle ", 8) + "\", " + schedule + ", " + DATES + "}"));
    }

    private void balanced(final long batch, final int amount, final String date) {
        line(batch, expense, "DEBIT", amount, date);
        line(batch, income, "CREDIT", amount, date);
    }

    private static void line(final long batch, final long account, final String side, final int amount, final String date) {
        FeignRawHttpHelper.post("/transactionbatches/" + batch + "/items",
                "{\"accountType\": \"GL\", \"glAccountId\": " + account + ", \"side\": \"" + side
                        + "\", \"currencyCode\": \"USD\", \"amount\": " + amount + ", \"valueDate\": \"" + date + "\", " + DATES + "}");
    }

    private static void submit(final long batch) {
        FeignRawHttpHelper.post("/transactionbatches/" + batch + "?command=submit", "{}");
    }

    private static JsonObject read(final long batch) {
        return json(FeignRawHttpHelper.get("/transactionbatches/" + batch));
    }

    private static String status(final long batch) {
        return read(batch).get("status").getAsString();
    }

    /** Date and amount of every entry the batch made on the expense account. */
    private List<String> posted(final long batch) {
        return StreamSupport
                .stream(json(FeignRawHttpHelper.get("/journalentries?limit=500&glAccountId=" + expense)).getAsJsonArray("pageItems")
                        .spliterator(), false)
                .map(JsonElement::getAsJsonObject).filter(e -> e.get("transactionId").getAsString().startsWith("TB-" + batch + "-"))
                .map(e -> date(e.getAsJsonArray("transactionDate")) + " " + e.get("amount").getAsBigDecimal().intValue()).toList();
    }

    private static String date(final JsonArray date) {
        return String.format("%04d-%02d-%02d", date.get(0).getAsInt(), date.get(1).getAsInt(), date.get(2).getAsInt());
    }

    private void makerChecker(final Boolean enabled, final boolean forSubmit) {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(MAKER_CHECKER,
                new PutGlobalConfigurationsRequest().enabled(enabled)));
        ok(() -> fineractClient().permissions().updatePermissions(new PutPermissionsRequest().putPermissionsItem(SUBMIT, forSubmit)));
    }

    private String user(final String... permissions) {
        final Long role = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TBL_", 8)).description("d"))).getResourceId();
        final PutRolesRoleIdPermissionsRequest given = new PutRolesRoleIdPermissionsRequest();
        for (final String permission : permissions) {
            given.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(role, given));
        final String username = Utils.uniqueRandomStringGenerator("tbl_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Batch")
                        .lastname("Tester").email(username + "@test.example.org").officeId(1L).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }

    private static long id(final String response) {
        return json(response).get("resourceId").getAsLong();
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
