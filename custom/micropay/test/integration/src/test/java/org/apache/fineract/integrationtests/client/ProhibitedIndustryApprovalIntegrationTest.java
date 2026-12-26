/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.util.List;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A customer in a prohibited industry is not active without an approval by another user, while the setting is on. */
public class ProhibitedIndustryApprovalIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String SETTING = "/configurations/name/require-prohibited-industry-approval";
    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"";
    private static final String ACTIVATE = "{\"activationDate\": \"2024-01-10\", " + DATES + "}";
    private static final String NOT_APPROVED = "error.msg.client.prohibited.industry.not.approved";

    private boolean settingBefore;
    private long allowed;
    private long prohibited;

    @BeforeEach
    void setUp() {
        this.settingBefore = read(SETTING).get("enabled").getAsBoolean();
        this.allowed = subIndustry(false);
        this.prohibited = subIndustry(true);
    }

    @AfterEach
    void restoreTheSetting() {
        setting(this.settingBefore);
    }

    @Test
    void nothingChangesWhileTheSettingIsOff() {
        setting(false);
        final long client = pendingClient(this.prohibited);
        FeignRawHttpHelper.post("/clients/" + client + "?command=activate", ACTIVATE);
        assertThat(status(client)).isEqualTo(300);
        assertThat(status(pendingAndActivate(null))).isEqualTo(300);
    }

    @Test
    void aProhibitedCustomerIsActivatedOnlyAfterAnotherUserApproves() {
        setting(true);
        final long client = pendingClient(this.prohibited);
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/clients/" + client + "?command=activate", ACTIVATE))
                .hasMessageContaining(NOT_APPROVED);

        final String approvals = "/clients/" + client + "/industry-approvals";
        final String request = approval(this.prohibited);
        assertThatThrownBy(() -> FeignRawHttpHelper.post(approvals, request)).hasMessageContaining("approval.same.user");
        final String reader = user("READ_CLIENT");
        assertThatThrownBy(() -> FeignRawHttpHelper.post(approvals, request, reader, PASSWORD)).hasMessageContaining("HTTP 403");
        final String approver = user("APPROVE_CLIENTINDUSTRY");
        FeignRawHttpHelper.post(approvals, request, approver, PASSWORD);

        final JsonObject shown = read(approvals);
        assertThat(shown.get("approvalRequired").getAsBoolean()).isTrue();
        assertThat(shown.get("prohibited").getAsBoolean()).isTrue();
        assertThat(shown.get("approved").getAsBoolean()).isTrue();
        assertThat(shown.getAsJsonArray("approvals")).hasSize(1);
        assertThat(shown.getAsJsonArray("approvals").get(0).getAsJsonObject().get("approvedByUsername").getAsString()).isEqualTo(approver);

        FeignRawHttpHelper.post("/clients/" + client + "?command=activate", ACTIVATE);
        assertThat(status(client)).isEqualTo(300);
    }

    @Test
    void anActiveCustomerMovesToAProhibitedIndustryOnlyAfterTheApproval() {
        setting(true);
        final long client = pendingAndActivate(this.allowed);
        final String move = "{\"subIndustryId\": " + this.prohibited + "}";
        assertThatThrownBy(() -> FeignRawHttpHelper.put("/clients/" + client, move)).hasMessageContaining(NOT_APPROVED);
        assertThatThrownBy(() -> FeignRawHttpHelper.put("/clients/" + client, "{\"subIndustryId\": null}"))
                .hasMessageContaining("error.msg.client.sub.industry.required");
        FeignRawHttpHelper.post("/clients/" + client + "/industry-approvals", approval(this.prohibited), user("APPROVE_CLIENTINDUSTRY"),
                PASSWORD);
        FeignRawHttpHelper.put("/clients/" + client, move);
        assertThat(read("/clients/" + client).get("subIndustryId").getAsLong()).isEqualTo(this.prohibited);
    }

    @Test
    void aCustomerIsNotCreatedActiveInAProhibitedIndustryOrWithoutOne() {
        setting(true);
        assertThatThrownBy(() -> create(this.prohibited, true)).hasMessageContaining("prohibited.industry.cannot.be.created.active");
        assertThatThrownBy(() -> create(null, true)).hasMessageContaining("error.msg.client.sub.industry.required");
        assertThat(status(create(this.allowed, true))).isEqualTo(300);
    }

    @Test
    void aPendingCustomerWithAnApprovalCanBeDeleted() {
        final long client = pendingClient(this.prohibited);
        FeignRawHttpHelper.post("/clients/" + client + "/industry-approvals", approval(this.prohibited), user("APPROVE_CLIENTINDUSTRY"),
                PASSWORD);
        for (String part : List.of("contacts", "identifiers")) {
            JsonParser.parseString(FeignRawHttpHelper.get("/clients/" + client + "/" + part)).getAsJsonArray()
                    .forEach(row -> FeignRawHttpHelper
                            .delete("/clients/" + client + "/" + part + "/" + row.getAsJsonObject().get("id").getAsLong()));
        }
        FeignRawHttpHelper.delete("/clients/" + client);
        assertThatThrownBy(() -> FeignRawHttpHelper.get("/clients/" + client)).hasMessageContaining("HTTP 404");
    }

    private static void setting(final boolean enabled) {
        FeignRawHttpHelper.put(SETTING, "{\"enabled\": " + enabled + "}");
    }

    private static String approval(final long subIndustry) {
        return "{\"subIndustryId\": " + subIndustry + ", \"reason\": \"Licensed dealer\"}";
    }

    private long pendingAndActivate(final Long subIndustry) {
        final long client = pendingClient(subIndustry);
        FeignRawHttpHelper.post("/clients/" + client + "?command=activate", ACTIVATE);
        return client;
    }

    private long pendingClient(final Long subIndustry) {
        final long client = create(subIndustry, false);
        FeignRawHttpHelper.post("/clients/" + client + "?command=submit", "{}");
        return client;
    }

    private long create(final Long subIndustry, final boolean active) {
        return id(
                FeignRawHttpHelper.post("/clients",
                        MicropayClientHelper.withOnboardingDefaults("{\"officeId\": 1, \"legalFormId\": 1, \"firstname\": \"Industry\", "
                                + "\"lastname\": \"Approval\", \"active\": " + active + ", "
                                + (active ? "\"activationDate\": \"2024-01-10\", " : "")
                                + (subIndustry == null ? "" : "\"subIndustryId\": " + subIndustry + ", ")
                                + "\"submittedOnDate\": \"2024-01-10\", " + DATES + "}")));
    }

    private static long subIndustry(final boolean prohibited) {
        final String code = Utils.uniqueRandomStringGenerator("PI", 8);
        return id(FeignRawHttpHelper.post("/subindustries", "{\"subIndustryCode\": \"" + code + "\", \"subIndustryName\": \"" + code
                + "\", \"industryId\": 1, \"prohibited\": " + prohibited + "}"));
    }

    private String user(final String permission) {
        final Long role = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("INDUSTRY_", 10)).description("test")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(role,
                new PutRolesRoleIdPermissionsRequest().putPermissionsItem(permission, true)));
        final String username = Utils.uniqueRandomStringGenerator("industry_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Industry")
                        .lastname("Approver").email(username + "@test.example.org").officeId(1L).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }

    private static int status(final long client) {
        return read("/clients/" + client).getAsJsonObject("status").get("id").getAsInt();
    }

    private static JsonObject read(final String path) {
        return JsonParser.parseString(FeignRawHttpHelper.get(path)).getAsJsonObject();
    }

    private static long id(final String result) {
        return JsonParser.parseString(result).getAsJsonObject().get("resourceId").getAsLong();
    }
}
