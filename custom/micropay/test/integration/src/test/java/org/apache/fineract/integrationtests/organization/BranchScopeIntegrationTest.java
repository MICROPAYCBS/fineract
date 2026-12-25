/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/** The advanced loan search of a branch user, and deleting a payment type or tiers that are in use. */
public class BranchScopeIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";

    @Test
    void theAdvancedLoanSearchCoversTheUsersBranches() {
        final Long branch = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final String user = user(branch);
        for (String status : List.of("all", "active")) {
            final String body = "{\"entities\": [\"loans\"], \"loanStatus\": [\"" + status + "\"], \"locale\": \"en\", "
                    + "\"dateFormat\": \"yyyy-MM-dd\"}";
            final JsonArray everything = JsonParser.parseString(FeignRawHttpHelper.post("/search/advance", body)).getAsJsonArray();
            assertThat(everything).isNotNull();
            assertThat(JsonParser.parseString(FeignRawHttpHelper.post("/search/advance", body, user, PASSWORD)).getAsJsonArray())
                    .as("a new branch has no loans").isEmpty();
        }
    }

    @Test
    void aPaymentTypeIsDeletedUnlessItIsInUse() {
        final long unused = paymentType();
        for (boolean active : new boolean[] { false, true }) {
            FeignRawHttpHelper.put("/paymenttypes/" + unused,
                    "{\"name\": \"" + Utils.uniqueRandomStringGenerator("PT ", 8) + "\", \"isActive\": " + active + "}");
        }
        ok(() -> fineractClient().paymentType().deleteCodePaymentType(unused));
        final List<Long> left = new java.util.ArrayList<>();
        for (JsonElement item : JsonParser.parseString(FeignRawHttpHelper.get("/paymenttypes")).getAsJsonArray()) {
            left.add(item.getAsJsonObject().get("id").getAsLong());
        }
        assertThat(left.contains(unused)).isFalse();

        final long used = paymentType();
        FeignRawHttpHelper.post("/charges",
                "{\"name\": \"" + Utils.uniqueRandomStringGenerator("Fee ", 8)
                        + "\", \"chargeAppliesTo\": 2, \"currencyCode\": \"USD\", \"amount\": 10, \"chargeTimeType\": 5, "
                        + "\"chargeCalculationType\": 1, \"chargePaymentMode\": 0, \"active\": true, \"enablePaymentType\": true, "
                        + "\"paymentTypeId\": " + used + ", \"locale\": \"en\"}");
        assertThatThrownBy(() -> ok(() -> fineractClient().paymentType().deleteCodePaymentType(used)))
                .hasMessageContaining("error.msg.payment.type.association.exist");
    }

    private static long paymentType() {
        return JsonParser
                .parseString(FeignRawHttpHelper.post("/paymenttypes",
                        "{\"name\": \"" + Utils.uniqueRandomStringGenerator("PT ", 8)
                                + "\", \"description\": \"d\", \"isCashPayment\": false, \"position\": 1}"))
                .getAsJsonObject().get("resourceId").getAsLong();
    }

    @Test
    void groupSavingsOfAnotherBranchAreNotFound() {
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        final Long home = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final Long other = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final String dates = "\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"";
        final long group = json("/groups",
                "{\"officeId\": " + other + ", \"name\": \"" + Utils.uniqueRandomStringGenerator("Group ", 8)
                        + "\", \"active\": true, \"activationDate\": \"2020-02-01\", \"submittedOnDate\": \"2020-02-01\", " + dates + "}")
                .get("groupId").getAsLong();
        final long product = json("/savingsproducts",
                "{\"name\": \"" + Utils.uniqueRandomStringGenerator("Savings ", 8) + "\", \"shortName\": \""
                        + Utils.uniqueRandomStringGenerator("", 4) + "\", \"currencyCode\": \"USD\", \"digitsAfterDecimal\": 2, "
                        + "\"inMultiplesOf\": 0, \"nominalAnnualInterestRate\": 0, \"interestCompoundingPeriodType\": 1, "
                        + "\"interestPostingPeriodType\": 4, \"interestCalculationType\": 1, \"interestCalculationDaysInYearType\": 365, "
                        + "\"accountingRule\": 1, \"locale\": \"en\"}")
                .get("resourceId").getAsLong();
        final String external = Utils.uniqueRandomStringGenerator("GS", 12);
        json("/savingsaccounts", "{\"groupId\": " + group + ", \"productId\": " + product + ", \"submittedOnDate\": \"2020-03-01\", "
                + "\"externalId\": \"" + external + "\", " + dates + "}");

        assertThat(found(external, user(other))).isEqualTo(1);
        assertThat(found(external, user(home))).isZero();
    }

    private int found(final String text, final String user) {
        return ok(() -> FineractFeignClientHelper.createNewFineractFeignClient(user, PASSWORD).search().searchData(text, "savings", false))
                .size();
    }

    private static JsonObject json(final String path, final String body) {
        return JsonParser.parseString(FeignRawHttpHelper.post(path, body)).getAsJsonObject();
    }

    private String user(final Long office) {
        final Long role = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("SEARCH_", 8)).description("d"))).getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(role,
                new PutRolesRoleIdPermissionsRequest().putPermissionsItem("ALL_FUNCTIONS_READ", true)));
        final String username = Utils.uniqueRandomStringGenerator("search_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Branch")
                        .lastname("User").email(username + "@test.example.org").officeId(office).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }
}
