/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.fraud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.util.List;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCodeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignFixedDepositHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignFixedDepositProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSchedulerHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.client.feign.modules.DepositRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.DepositTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The fraud controls against the real database and the real savings accounts: holds, the blacklist, beneficial owners,
 * risk scores with an override approved by a second user, and a suspicious transaction report from draft to submitted.
 */
public class FraudControlsIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String DAY = ClientTestData.DEFAULT_ACTIVATION_DATE;
    private static final String BLOCK_DEBIT = "SavingsAccountSubStatusEnum.blockDebit";
    private static final String BLOCK = "SavingsAccountSubStatusEnum.block";

    private Long productId;

    @BeforeAll
    void createProduct() {
        productId = new FeignSavingsProductHelper(fineractClient()).createDefaultSavingsProduct().getResourceId();
    }

    @Test
    void aHoldOnACustomerBlocksEveryAccountUntilItIsReleased() {
        final Long client = person();
        final Long first = account(client);
        final Long second = account(client);
        new FeignSavingsTransactionHelper(fineractClient()).deposit(first, "1000", DAY);

        final long hold = post("/fraud/holds",
                "{\"entityType\": \"CLIENT\", \"entityId\": " + client + ", \"reason\": \"Unusual withdrawals\"}").get("resourceId")
                .getAsLong();
        assertThat(new FeignSavingsTransactionHelper(fineractClient()).withdrawExpectingError(first, "10", DAY).getStatus()).isEqualTo(403);
        assertThat(subStatus(second)).isEqualTo(BLOCK_DEBIT);
        Assertions
                .assertThatThrownBy(
                        () -> post("/fraud/holds", "{\"entityType\": \"CLIENT\", \"entityId\": " + client + ", \"reason\": \"Again\"}"))
                .hasMessageContaining("error.msg.fraud.hold.already.active");
        assertThat(get("/fraud/holds?entityType=CLIENT&status=ACTIVE&entityId=" + client).getAsJsonArray().size()).isEqualTo(1);

        post("/fraud/holds/" + hold + "?command=release", "{\"note\": \"Customer explained\"}");
        assertThat(subStatus(first)).isNotEqualTo(BLOCK_DEBIT);
        assertThat(subStatus(second)).isNotEqualTo(BLOCK_DEBIT);
        new FeignSavingsTransactionHelper(fineractClient()).withdraw(first, "10", DAY);
    }

    @Test
    void aHoldIsReleasedWhenAFixedDepositHasMaturedSinceAndItsMoneyCanBePaidOut() {
        final Long client = person();
        final Long open = account(client);
        final Long ended = fixedDeposit(client);
        final long hold = post("/fraud/holds", "{\"entityType\": \"CLIENT\", \"entityId\": " + client + ", \"reason\": \"Check\"}")
                .get("resourceId").getAsLong();
        assertThat(subStatus(ended)).isEqualTo(BLOCK_DEBIT);
        new FeignSchedulerHelper(fineractClient()).executeAndAwaitJob("Update Deposit Accounts Maturity details");

        post("/fraud/holds/" + hold + "?command=release", "{}");

        assertThat(get("/fraud/holds/" + hold).getAsJsonObject().get("status").getAsString()).isEqualTo("RELEASED");
        assertThat(subStatus(open)).isNotEqualTo(BLOCK_DEBIT);

        // a hold placed after maturity keeps the money too
        final FeignFixedDepositHelper deposits = new FeignFixedDepositHelper(fineractClient());
        final long second = post("/fraud/holds", "{\"entityType\": \"CLIENT\", \"entityId\": " + client + ", \"reason\": \"Again\"}")
                .get("resourceId").getAsLong();
        Assertions.assertThatThrownBy(() -> deposits.close(ended, "04 May 2012", 100, null)).hasStackTraceContaining("blocked for debits");
        post("/fraud/holds/" + second + "?command=release", "{}");
        deposits.close(ended, "04 May 2012", 100, null);
    }

    @Test
    void aHoldTakesTheLongestReasonItAccepts() {
        final Long savings = account(person());
        final String reason = "x".repeat(500);

        final long hold = post("/fraud/holds",
                "{\"entityType\": \"SAVINGS_ACCOUNT\", \"entityId\": " + savings + ", \"reason\": \"" + reason + "\"}").get("resourceId")
                .getAsLong();

        assertThat(subStatus(savings)).isEqualTo(BLOCK_DEBIT);
        assertThat(get("/fraud/holds/" + hold).getAsJsonObject().get("reason").getAsString()).isEqualTo(reason);
    }

    @Test
    void aBlacklistEntryBlocksMoneyAndNewAccountsUntilItIsRemoved() {
        final Long client = person();
        final Long savings = account(client);
        final long reason = codeValue("BlacklistReason", "Confirmed fraud");

        final long entry = post("/clients/" + client + "/blacklist", "{\"reasonId\": " + reason
                + ", \"reference\": \"Case-7\", \"blockAccountOpening\": true, \"blockDeposits\": true, \"blockWithdrawals\": true}")
                .get("resourceId").getAsLong();
        assertThat(subStatus(savings)).isEqualTo(BLOCK);
        Assertions.assertThatThrownBy(() -> account(client)).hasStackTraceContaining("blacklisted");
        final String account = ok(() -> fineractClient().clients().retrieveOneClient(client, Boolean.FALSE)).getAccountNo();
        for (String search : List.of(account, "case-7")) {
            assertThat(contains(get("/clients/blacklist?inForce=true&limit=1000&search=" + search), entry)).isTrue();
        }

        // a hold placed meanwhile keeps the withdrawals blocked once the entry is gone
        final long hold = post("/fraud/holds", "{\"entityType\": \"CLIENT\", \"entityId\": " + client + ", \"reason\": \"Check\"}")
                .get("resourceId").getAsLong();
        post("/clients/" + client + "/blacklist/" + entry + "?command=remove", "{\"note\": \"Cleared\"}");
        assertThat(subStatus(savings)).isEqualTo(BLOCK_DEBIT);
        post("/fraud/holds/" + hold + "?command=release", "{}");
        assertThat(subStatus(savings)).isNotEqualTo(BLOCK_DEBIT);
        account(client);
    }

    @Test
    void theOwnersOfAnOrganisationHoldAtMostAllOfIt() {
        final Long company = company();
        final long owner = post("/clients/" + company + "/ubos", "{\"uboName\": \"Jane Doe\", \"ownershipPercentage\": 60, \"pep\": true}")
                .get("resourceId").getAsLong();
        Assertions
                .assertThatThrownBy(
                        () -> post("/clients/" + company + "/ubos", "{\"uboName\": \"John Doe\", \"ownershipPercentage\": 40.01}"))
                .hasMessageContaining("error.msg.client.ubo.ownership.exceeds.100");
        FeignRawHttpHelper.put("/clients/" + company + "/ubos/" + owner, "{\"ownershipPercentage\": 59.5}");

        final JsonObject owners = get("/clients/" + company + "/ubos").getAsJsonObject();
        assertThat(owners.get("totalActiveOwnership").getAsBigDecimal()).isEqualByComparingTo("59.5");
        assertThat(owners.get("hasSignificantOwner").getAsBoolean()).isTrue();
        Assertions.assertThatThrownBy(() -> post("/clients/" + person() + "/ubos", "{\"uboName\": \"A\", \"ownershipPercentage\": 5}"))
                .hasMessageContaining("error.msg.client.ubo.not.organisation");
    }

    @Test
    void aRiskTierIsOverriddenOnceASecondUserAgrees() {
        final Long client = person();
        post("/clients/" + client + "/riskscore?command=recalculate", "{}");
        final String computed = get("/clients/" + client + "/riskscore").getAsJsonObject().get("computedTier").getAsString();

        final long override = post("/clients/" + client + "/riskscore/overrides",
                "{\"tier\": \"VERY_HIGH\", \"reason\": \"Adverse media\"}").get("resourceId").getAsLong();
        final String approve = "/clients/" + client + "/riskscore/overrides/" + override + "?command=approve";
        Assertions.assertThatThrownBy(() -> post(approve, "{}")).hasMessageContaining("error.msg.client.risk.override.same.user");
        FeignRawHttpHelper.post(approve, "{\"note\": \"Agreed\"}", secondUser(), PASSWORD);

        final JsonObject score = get("/clients/" + client + "/riskscore").getAsJsonObject();
        assertThat(score.get("effectiveTier").getAsString()).isEqualTo("VERY_HIGH");
        assertThat(score.get("computedTier").getAsString()).isEqualTo(computed);
        assertThat(score.getAsJsonArray("history").size()).isGreaterThanOrEqualTo(2);
        post("/clients/" + client + "/riskscore?command=review", "{\"note\": \"Reviewed\"}");
        assertThat(get("/clients/" + client + "/riskscore").getAsJsonObject().get("reviewNote").getAsString()).isEqualTo("Reviewed");
    }

    @Test
    void aSuspiciousTransactionReportGoesFromDraftToSubmitted() {
        final Long client = person();
        final Long savings = account(client);
        final Long deposit = new FeignSavingsTransactionHelper(fineractClient()).deposit(savings, "19500000", DAY).getResourceId();

        final JsonObject created = post("/fia/reports",
                "{\"reportType\": \"STR\", \"clientId\": " + client
                        + ", \"grounds\": \"Several cash deposits just under the reporting threshold.\", \"alerts\": [{\"alertId\": 987654,"
                        + " \"snapshot\": {\"reasons\": [{\"code\": \"STRUCTURING\", \"detail\": \"Just under\"}]}}],"
                        + " \"transactions\": [{\"accountType\": \"SAVINGS\", \"transactionId\": " + deposit + "}]}");
        final long report = created.get("resourceId").getAsLong();
        final String path = "/fia/reports/" + report;
        JsonObject read = get(path).getAsJsonObject();
        assertThat(read.getAsJsonArray("transactions").size()).isEqualTo(1);
        assertThat(read.getAsJsonObject("party").get("clientId").getAsLong()).isEqualTo(client);
        assertThat(contains(get("/fia/reports?status=DRAFT&clientId=" + client), report)).isTrue();

        post(path + "?command=submit", "{}");
        Assertions.assertThatThrownBy(() -> post(path + "?command=approve", "{}")).hasMessageContaining("error.msg.fia.report.same.user");
        FeignRawHttpHelper.post(path + "?command=reject", "{\"reason\": \"Say what was done\"}", secondUser(), PASSWORD);
        FeignRawHttpHelper.put(path, "{\"actionTaken\": \"Account placed under review\"}");

        read = get(path).getAsJsonObject();
        assertThat(read.get("status").getAsString()).isEqualTo("DRAFT");
        assertThat(read.getAsJsonArray("transactions").size()).isEqualTo(1);
        assertThat(read.getAsJsonArray("events").size()).isEqualTo(4);
        assertThat(FeignRawHttpHelper.get(path + "/export?format=csv")).contains("Several cash deposits", "Just under");
    }

    private static JsonObject post(final String path, final String json) {
        return JsonParser.parseString(FeignRawHttpHelper.post(path, json)).getAsJsonObject();
    }

    private static JsonElement get(final String path) {
        return JsonParser.parseString(FeignRawHttpHelper.get(path));
    }

    private static boolean contains(final JsonElement page, final long id) {
        final JsonArray items = page.getAsJsonObject().getAsJsonArray("pageItems");
        return items.asList().stream().anyMatch(i -> i.getAsJsonObject().get("id").getAsLong() == id);
    }

    private static Long person() {
        return MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient()).getClientId();
    }

    private Long company() {
        final Long constitution = new FeignCodeHelper(fineractClient()).createCodeValue("Constitution",
                Utils.uniqueRandomStringGenerator("LTD_", 6), 1);
        return MicropayClientHelper.createClient(ClientRequestBuilders.activeEntityClient(constitution)).getClientId();
    }

    private Long account(final Long client) {
        return new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(client, productId, DAY);
    }

    private Long fixedDeposit(final Long client) {
        final Long product = new FeignFixedDepositProductHelper(fineractClient()).createProduct(DepositRequestBuilders
                .withChart(DepositRequestBuilders.fixedDepositProduct(), "01 March 2011", null, DepositTestData.periodRangeChartSlabs()))
                .getResourceId();
        final FeignFixedDepositHelper deposits = new FeignFixedDepositHelper(fineractClient());
        final Long id = deposits.submitApplication(
                DepositRequestBuilders.fixedDepositAccount(client, product, DAY, DepositTestData.PreClosurePenalInterestOnType.WHOLE_TERM))
                .getSavingsId();
        deposits.approve(id, DAY);
        deposits.activate(id, DAY);
        return id;
    }

    private String subStatus(final Long savings) {
        return new FeignSavingsHelper(fineractClient()).getSavingsSubStatus(savings).getCode();
    }

    private static long codeValue(final String code, final String value) {
        final long codeId = get("/codes/name/" + code).getAsJsonObject().get("id").getAsLong();
        return get("/codes/" + codeId + "/codevalues").getAsJsonArray().asList().stream().map(JsonElement::getAsJsonObject)
                .filter(v -> value.equals(v.get("name").getAsString())).findFirst().orElseThrow().get("id").getAsLong();
    }

    /** A user other than the one who prepares, who may approve overrides and reject reports. */
    private String secondUser() {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("FRAUD_", 8)).description("Fraud approver")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, new PutRolesRoleIdPermissionsRequest()
                .putPermissionsItem("APPROVE_CLIENTRISKOVERRIDE", true).putPermissionsItem("REJECT_FIAREPORT", true)));
        final String username = Utils.uniqueRandomStringGenerator("fraud_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Fraud")
                        .lastname("Approver").email(username + "@test.example.org").officeId(1L).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return username;
    }
}
