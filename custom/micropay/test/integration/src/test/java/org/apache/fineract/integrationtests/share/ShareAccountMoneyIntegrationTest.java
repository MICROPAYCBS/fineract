/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.share;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Where the money of a share purchase or redemption goes: the linked savings account, the general ledger and the
 * product's subscribed shares, and who may move it.
 */
public class ShareAccountMoneyIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String DAY = ClientTestData.DEFAULT_ACTIVATION_DATE;
    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"dd MMMM yyyy\"";
    private static final int LIABILITY_TRANSFER = 200;
    private static final int SHARE_PURCHASE = 14;
    private static final int SHARE_REDEEM = 15;

    private FeignAccountHelper accounts;
    private Long savingsProduct;
    private Long reference;
    private Long suspense;
    private Long equity;
    private Long income;
    private Long transfer;

    @BeforeAll
    void createAccounts() {
        accounts = new FeignAccountHelper(fineractClient());
        savingsProduct = new FeignSavingsProductHelper(fineractClient()).createDefaultSavingsProduct().getResourceId();
        reference = id(accounts.createAssetAccount(name("Share cash ")));
        suspense = id(accounts.createLiabilityAccount(name("Share suspense ")));
        equity = id(accounts.createEquityAccount(name("Share equity ")));
        income = id(accounts.createIncomeAccount(name("Share fees ")));
        transfer = liabilityTransferAccount();
    }

    @Test
    void undoingTheApprovalOfAPurchasePaidFromSavingsReturnsTheMoney() {
        final Long client = person(1L);
        final Long savings = savings(client, "1000");
        final Long product = shareProduct("");
        final Long account = apply(client, savings, product, 10, "\"useSavings\": true");
        approve(account);
        Assertions.assertThat(balance(savings)).isEqualByComparingTo("900");

        command(account, "undoapproval", "{}");

        Assertions.assertThat(balance(savings)).isEqualByComparingTo("1000");
        Assertions.assertThat(totals(account)).isEmpty();

        approve(account);
        Assertions.assertThat(balance(savings)).isEqualByComparingTo("900");
    }

    @Test
    void undoingAnApprovalOrClosingFreesTheSharesOfTheProduct() {
        final Long client = person(1L);
        final Long savings = savings(client, null);
        final Long product = shareProduct("", 10);
        final Long first = apply(client, savings, product, 10, "");
        final Long second = apply(client, savings, product, 10, "");
        approve(first);
        Assertions.assertThatThrownBy(() -> approve(second)).hasMessageContaining("shares");

        command(first, "undoapproval", "{}");
        approve(second);
        activate(second);
        Assertions.assertThatThrownBy(() -> approve(first)).hasMessageContaining("shares");

        command(second, "close", "{\"closedDate\": \"" + DAY + "\", " + DATES + "}");
        approve(first);
    }

    @Test
    void aRedemptionFeeIsPostedOnceAndTheRestReachesSavings() {
        final Long client = person(1L);
        final Long savings = savings(client, "1000");
        final long fee = shareCharge(SHARE_REDEEM, 5);
        final Long account = apply(client, savings, shareProduct("\"chargesSelected\": [{\"id\": " + fee + "}],"), 10,
                "\"useSavings\": true, \"charges\": [{\"chargeId\": " + fee + ", \"amount\": 5}]");
        approve(account);
        activate(account);
        Assertions.assertThat(balance(savings)).isEqualByComparingTo("900");

        redeem(account, 4, "\"useSavings\": true");

        Assertions.assertThat(balance(savings)).isEqualByComparingTo("935");
        final Map<Long, BigDecimal> totals = totals(account);
        // credits are positive: 10 shares bought at 10 and 4 redeemed, 5 of it kept as the fee
        Assertions.assertThat(totals.get(equity)).isEqualByComparingTo("60");
        Assertions.assertThat(totals.get(income)).isEqualByComparingTo("5");
        Assertions.assertThat(totals.get(transfer)).isEqualByComparingTo("-65");
    }

    @Test
    void aPurchaseFeeIsTakenFromSavingsAndGivenBackWhenTheApprovalIsUndone() {
        final Long client = person(1L);
        final Long savings = savings(client, "1000");
        final long fee = shareCharge(SHARE_PURCHASE, 5);
        final Long account = apply(client, savings, shareProduct("\"chargesSelected\": [{\"id\": " + fee + "}],"), 10,
                "\"useSavings\": true, \"charges\": [{\"chargeId\": " + fee + ", \"amount\": 5}]");

        approve(account);

        Assertions.assertThat(balance(savings)).isEqualByComparingTo("895");
        Assertions.assertThat(totals(account).get(equity)).isEqualByComparingTo("100");
        Assertions.assertThat(totals(account).get(income)).isEqualByComparingTo("5");
        command(account, "undoapproval", "{}");
        Assertions.assertThat(balance(savings)).isEqualByComparingTo("1000");
        Assertions.assertThat(totals(account)).isEmpty();
    }

    @Test
    void thePaymentDetailsOfAPurchaseAndARedemptionAreKeptAndRouteTheMoney() {
        final Long bank = id(accounts.createAssetAccount(name("Share bank ")));
        final long paymentType = json(FeignRawHttpHelper.post("/paymenttypes",
                "{\"name\": \"" + name("Bank ") + "\", \"description\": \"d\", \"isCashPayment\": false, \"position\": 1}"))
                .get("resourceId").getAsLong();
        final String paid = "\"paymentTypeId\": " + paymentType + ", \"receiptNumber\": \"R-7\"";
        final Long client = person(1L);
        final Long product = shareProduct("\"paymentChannelToFundSourceMappings\": [{\"paymentTypeId\": " + paymentType
                + ", \"fundSourceAccountId\": " + bank + "}],");

        final Long account = apply(client, savings(client, null), product, 10, paid);
        approve(account);
        activate(account);
        Assertions.assertThat(totals(account, bank).get(bank)).isEqualByComparingTo("-100");
        redeem(account, 4, paid);

        Assertions.assertThat(totals(account, bank).get(bank)).isEqualByComparingTo("-60");
        Assertions.assertThat(totals(account)).doesNotContainKey(reference);
        Assertions.assertThat(share(account).getAsJsonArray("purchasedShares").asList()).hasSize(2).allSatisfy(t -> Assertions
                .assertThat(t.getAsJsonObject().getAsJsonObject("paymentDetailData").get("receiptNumber").getAsString()).isEqualTo("R-7"));
    }

    @Test
    void onlyTheOwnBranchMayWorkOnAShareAccount() {
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        final Long home = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final Long other = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final Long client = person(home);
        final Long account = apply(client, savings(client, null), shareProduct(""), 10, "");
        final String stranger = user(other);

        Assertions.assertThatThrownBy(() -> FeignRawHttpHelper.post("/accounts/share/" + account + "?command=approve",
                "{\"approvedDate\": \"" + DAY + "\", " + DATES + "}", stranger, PASSWORD)).hasMessageContaining("HTTP 403");
        FeignRawHttpHelper.post("/accounts/share/" + account + "?command=approve", "{\"approvedDate\": \"" + DAY + "\", " + DATES + "}",
                user(home), PASSWORD);
    }

    private Long apply(final Long client, final Long savings, final Long product, final int shares, final String more) {
        return json(FeignRawHttpHelper.post("/accounts/share",
                "{\"clientId\": " + client + ", \"productId\": " + product + ", \"savingsAccountId\": " + savings
                        + ", \"requestedShares\": " + shares + ", \"submittedDate\": \"" + DAY + "\", \"applicationDate\": \"" + DAY
                        + "\", " + (more.isEmpty() ? "" : more + ", ") + DATES + "}"))
                .get("resourceId").getAsLong();
    }

    private static void approve(final Long account) {
        command(account, "approve", "{\"approvedDate\": \"" + DAY + "\", " + DATES + "}");
    }

    private static void activate(final Long account) {
        command(account, "activate", "{\"activatedDate\": \"" + DAY + "\", " + DATES + "}");
    }

    private static void redeem(final Long account, final int shares, final String more) {
        command(account, "redeemshares",
                "{\"requestedShares\": " + shares + ", \"requestedDate\": \"" + DAY + "\", " + more + ", " + DATES + "}");
    }

    private static void command(final Long account, final String command, final String body) {
        FeignRawHttpHelper.post("/accounts/share/" + account + "?command=" + command, body);
    }

    private static JsonObject share(final Long account) {
        return json(FeignRawHttpHelper.get("/accounts/share/" + account));
    }

    /**
     * What the share account's entries add up to on each GL account, credits positive, without accounts that end at 0.
     */
    private Map<Long, BigDecimal> totals(final Long account, final Long... more) {
        final Map<Long, BigDecimal> totals = new TreeMap<>();
        for (Long gl : List.of(reference, suspense, equity, income, transfer)) {
            add(totals, account, gl);
        }
        for (Long gl : more) {
            add(totals, account, gl);
        }
        return totals;
    }

    private void add(final Map<Long, BigDecimal> totals, final Long account, final Long gl) {
        BigDecimal total = BigDecimal.ZERO;
        for (JsonElement item : journalEntries(gl)) {
            final JsonObject entry = item.getAsJsonObject();
            if (entry.has("entityId") && entry.get("entityId").getAsLong() == account
                    && entry.getAsJsonObject("entityType").get("value").getAsString().toLowerCase(Locale.ROOT).contains("share")) {
                final BigDecimal amount = entry.get("amount").getAsBigDecimal();
                total = "CREDIT".equals(entry.getAsJsonObject("entryType").get("value").getAsString()) ? total.add(amount)
                        : total.subtract(amount);
            }
        }
        if (total.signum() != 0) {
            totals.put(gl, total);
        }
    }

    /** Every page: the server returns at most 100 entries at a time, and the transfer account is shared by all runs. */
    private static JsonArray journalEntries(final Long gl) {
        final JsonArray entries = new JsonArray();
        JsonArray page;
        do {
            page = json(FeignRawHttpHelper.get("/journalentries?limit=100&offset=" + entries.size() + "&glAccountId=" + gl))
                    .getAsJsonArray("pageItems");
            entries.addAll(page);
        } while (!page.isEmpty());
        return entries;
    }

    private Long shareProduct(final String more) {
        return shareProduct(more, 10000);
    }

    private Long shareProduct(final String more, final int issued) {
        return json(FeignRawHttpHelper.post("/products/share", "{\"name\": \"" + name("Shares ") + "\", \"shortName\": \""
                + Utils.uniqueRandomStringGenerator("", 4)
                + "\", \"description\": \"d\", \"currencyCode\": \"USD\", \"digitsAfterDecimal\": 2, \"inMultiplesOf\": 0, \"locale\": \"en\", "
                + more + "\"totalShares\": 10000, \"sharesIssued\": " + issued
                + ", \"unitPrice\": 10, \"minimumShares\": 1, \"nominalShares\": 20, "
                + "\"maximumShares\": 1000, \"allowDividendCalculationForInactiveClients\": true, \"accountingRule\": 2, "
                + "\"shareReferenceId\": " + reference + ", \"shareSuspenseId\": " + suspense + ", \"shareEquityId\": " + equity
                + ", \"incomeFromFeeAccountId\": " + income + "}")).get("resourceId").getAsLong();
    }

    private static long shareCharge(final int time, final int amount) {
        return json(FeignRawHttpHelper.post("/charges",
                "{\"name\": \"" + name("Share fee ") + "\", \"chargeAppliesTo\": 4, \"currencyCode\": \"USD\", \"amount\": " + amount
                        + ", \"chargeTimeType\": " + time + ", \"chargeCalculationType\": 1, \"chargePaymentMode\": 0, \"active\": true, "
                        + "\"penalty\": false, \"locale\": \"en\"}"))
                .get("resourceId").getAsLong();
    }

    private Long liabilityTransferAccount() {
        for (JsonElement item : JsonParser.parseString(FeignRawHttpHelper.get("/financialactivityaccounts")).getAsJsonArray()) {
            final JsonObject mapping = item.getAsJsonObject();
            if (mapping.getAsJsonObject("financialActivityData").get("id").getAsInt() == LIABILITY_TRANSFER) {
                return mapping.getAsJsonObject("glAccountData").get("id").getAsLong();
            }
        }
        final Long account = id(accounts.createLiabilityAccount(name("Liability transfer ")));
        FeignRawHttpHelper.post("/financialactivityaccounts",
                "{\"financialActivityId\": " + LIABILITY_TRANSFER + ", \"glAccountId\": " + account + "}");
        return account;
    }

    private Long savings(final Long client, final String deposit) {
        final Long account = new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(client, savingsProduct, DAY);
        if (deposit != null) {
            new FeignSavingsTransactionHelper(fineractClient()).deposit(account, deposit, DAY);
        }
        return account;
    }

    private static BigDecimal balance(final Long savings) {
        return json(FeignRawHttpHelper.get("/savingsaccounts/" + savings)).getAsJsonObject("summary").get("accountBalance")
                .getAsBigDecimal();
    }

    private static Long person(final Long office) {
        return MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(office)).getClientId();
    }

    private String user(final Long office) {
        final Long role = ok(() -> fineractClient().roles().createRole(new PostRolesRequest().name(name("SHARES_")).description("d")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(role,
                new PutRolesRoleIdPermissionsRequest().putPermissionsItem("APPROVE_SHAREACCOUNT", true)));
        final String username = Utils.uniqueRandomStringGenerator("shares_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Share")
                        .lastname("Officer").email(username + "@test.example.org").officeId(office).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }

    private static Long id(final Account account) {
        return account.getAccountID().longValue();
    }

    private static String name(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
