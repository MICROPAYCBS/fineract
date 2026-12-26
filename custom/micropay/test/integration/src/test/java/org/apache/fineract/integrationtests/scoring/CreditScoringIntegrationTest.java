/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Scoring through the life of a loan, overrides, limit policies and the branch limit. */
public class CreditScoringIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"";

    private Long branch;
    private Long client;
    private long product;
    private String scorecard;
    private long reason;

    @BeforeAll
    void setUpScoring() {
        branch = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        client = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(branch)).getClientId();
        product = id(FeignRawHttpHelper.post("/loanproducts",
                "{\"name\": \"" + name("Scored ") + "\", \"shortName\": \"" + Utils.uniqueRandomStringGenerator("", 4)
                        + "\", \"currencyCode\": \"USD\", \"digitsAfterDecimal\": 2, \"inMultiplesOf\": 0, \"principal\": 1000, "
                        + "\"interestRateFrequencyType\": 2, \"daysInMonthType\": 30, \"daysInYearType\": 360, "
                        + "\"isInterestRecalculationEnabled\": false, \"accountingRule\": 1, " + TERMS + "}"));
        // every loan is referred, and declined while the client has another active loan
        scorecard = activeScorecard(
                "{\"ruleType\": \"characteristic\", \"characteristic\": \"CLIENT_ACTIVE_LOANS\", \"operator\": \"gte\", "
                        + "\"value\": \"1\", \"outcome\": \"decline\", \"reasonCode\": \"HAS_LOAN\"}");
        FeignRawHttpHelper.put("/scoring/products/" + product, "{\"scorecardCode\": \"" + scorecard + "\", \"mode\": \"ENFORCED\"}");
        for (JsonElement code : JsonParser.parseString(FeignRawHttpHelper.get("/codes")).getAsJsonArray()) {
            if ("ScoringOverrideReason".equals(code.getAsJsonObject().get("name").getAsString())) {
                reason = json(FeignRawHttpHelper.post("/codes/" + code.getAsJsonObject().get("id").getAsLong() + "/codevalues",
                        "{\"name\": \"" + name("Reason ") + "\", \"isActive\": true, \"position\": 1}")).get("subResourceId").getAsLong();
            }
        }
    }

    @Test
    void anOverrideCoversWhatWasKnownOnly() {
        final long first = loan();
        final long second = loan();
        assertThat(latest(second).get("outcome").getAsString()).isEqualTo("REFER");
        override(second, "approve", null);
        approve(second);
        approve(first);
        disburse(first);

        assertThatThrownBy(() -> disburse(second)).as("the client took another loan after the override")
                .hasMessageContaining("error.msg.scoring.loan.declined");
        assertThat(latest(second).get("trigger").getAsString()).isEqualTo("DISBURSE");
        assertThat(latest(second).get("reasonCodes").toString()).contains("HAS_LOAN");

        final long third = loan();
        assertThatThrownBy(() -> approve(third)).hasMessageContaining("error.msg.scoring.loan.declined");
        override(third, "REFER", null);
        approve(third);
        disburse(third);
        assertThat(latest(third).get("outcome").getAsString()).as("declined for the reason that was overridden").isEqualTo("DECLINE");
    }

    @Test
    void anotherBranchCannotReadScoreOrOverride() {
        final Long other = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(branch)).getClientId();
        final Long home = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final long loan = loan(other);
        final long decision = latest(loan).get("id").getAsLong();
        final String stranger = user(home);
        final String officer = user(branch);

        assertThatThrownBy(() -> FeignRawHttpHelper.post("/scoring/loans/" + loan + "?command=score", "{}", stranger, PASSWORD))
                .hasMessageContaining("HTTP 403");
        assertThatThrownBy(() -> override(loan, "APPROVE", stranger)).hasMessageContaining("HTTP 403");
        final long draft = draft("LIMITED_" + Utils.uniqueRandomStringGenerator("", 6).toUpperCase(), "");
        final String trial = "{\"loanId\": " + loan + "}";
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/scoring/scorecards/" + draft + "?command=test", trial, stranger, PASSWORD))
                .hasMessageContaining("HTTP 404");
        assertThat(latest(loan).get("id").getAsLong()).isEqualTo(decision);

        FeignRawHttpHelper.post("/scoring/scorecards/" + draft + "?command=test", trial, officer, PASSWORD);
        override(loan, "APPROVE", officer);
        FeignRawHttpHelper.post("/scoring/loans/" + loan + "?command=score", "{}", officer, PASSWORD);
        assertThat(latest(loan).get("trigger").getAsString()).isEqualTo("MANUAL");
    }

    @Test
    void aLimitPolicyIsChangedWithoutChangingItsGrades() {
        final String code = "LIMIT_" + Utils.uniqueRandomStringGenerator("", 6).toUpperCase();
        final String policy = "{\"code\": \"" + code + "\", \"name\": \"n\", \"scorecardCode\": \"" + scorecard + "\", \"loanProductId\": "
                + product + ", \"officeId\": " + branch + ", \"bands\": [{\"grade\": \"C\", \"maxAmount\": 500}, "
                + "{\"grade\": \"D\", \"maxAmount\": 100}], \"mode\": ";
        final long id = id(FeignRawHttpHelper.post("/scoring/limit-policies", policy + "\"ADVISORY\"}"));
        FeignRawHttpHelper.put("/scoring/limit-policies/" + id, policy + "\"off\"}");
        final JsonObject saved = json(FeignRawHttpHelper.get("/scoring/limit-policies/" + id));
        assertThat(saved.get("mode").getAsString()).isEqualTo("OFF");
        assertThat(saved.getAsJsonArray("bands")).hasSize(2);
    }

    // ---- requests

    private static final String TERMS = "\"numberOfRepayments\": 4, \"repaymentEvery\": 1, \"repaymentFrequencyType\": 2, "
            + "\"interestRatePerPeriod\": 1, \"amortizationType\": 1, \"interestType\": 1, \"interestCalculationPeriodType\": 1, "
            + "\"transactionProcessingStrategyCode\": \"mifos-standard-strategy\", " + DATES;

    private long loan() {
        return loan(client);
    }

    private long loan(final Long borrower) {
        return json(FeignRawHttpHelper.post("/loans",
                "{\"clientId\": " + borrower + ", \"productId\": " + product + ", \"loanType\": \"individual\", \"principal\": 1000, "
                        + "\"loanTermFrequency\": 4, \"loanTermFrequencyType\": 2, \"submittedOnDate\": \"2024-06-01\", "
                        + "\"expectedDisbursementDate\": \"2024-06-01\", " + TERMS + "}"))
                .get("loanId").getAsLong();
    }

    private static void approve(final long loan) {
        FeignRawHttpHelper.post("/loans/" + loan + "?command=approve", "{\"approvedOnDate\": \"2024-06-01\", " + DATES + "}");
    }

    private static void disburse(final long loan) {
        FeignRawHttpHelper.post("/loans/" + loan + "?command=disburse",
                "{\"actualDisbursementDate\": \"2024-06-01\", \"transactionAmount\": 1000, " + DATES + "}");
    }

    private static JsonObject latest(final long loan) {
        return JsonParser.parseString(FeignRawHttpHelper.get("/scoring/decisions?loanId=" + loan)).getAsJsonArray().get(0)
                .getAsJsonObject();
    }

    private void override(final long loan, final String outcome, final String user) {
        final String path = "/scoring/decisions/" + latest(loan).get("id").getAsLong() + "?command=override";
        final String body = "{\"toOutcome\": \"" + outcome + "\", \"reasonId\": " + reason + "}";
        if (user == null) {
            FeignRawHttpHelper.post(path, body);
        } else {
            FeignRawHttpHelper.post(path, body, user, PASSWORD);
        }
    }

    private static String activeScorecard(final String rule) {
        final String code = "CARD_" + Utils.uniqueRandomStringGenerator("", 6).toUpperCase();
        FeignRawHttpHelper.post("/scoring/scorecards/" + draft(code, rule) + "?command=activate", "{}");
        return code;
    }

    private static long draft(final String code, final String rule) {
        return id(FeignRawHttpHelper.post("/scoring/scorecards",
                "{\"code\": \"" + code + "\", \"name\": \"n\", \"type\": \"APPLICATION\", \"basePoints\": 100, \"gradeBands\": "
                        + "[{\"grade\": \"C\", \"minScore\": 0, \"maxScore\": 1000, \"outcome\": \"refer\"}], \"rules\": [" + rule + "]}"));
    }

    private String user(final Long office) {
        final Long role = ok(() -> fineractClient().roles().createRole(new PostRolesRequest().name(name("SCORE_")).description("d")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest given = new PutRolesRoleIdPermissionsRequest();
        for (String permission : List.of("ALL_FUNCTIONS_READ", "SCORE_LOAN", "OVERRIDE_SCORING_DECISION")) {
            given.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(role, given));
        final String username = Utils.uniqueRandomStringGenerator("score_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Loan")
                        .lastname("Officer").email(username + "@test.example.org").officeId(office).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }

    private static long id(final String response) {
        return json(response).get("resourceId").getAsLong();
    }

    private static String name(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
