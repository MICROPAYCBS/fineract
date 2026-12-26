/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.privacy;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import com.micropay.fineract.integrationtests.MicropayClientHelper;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.FineractMultipartEncoder.MultipartData;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.DocumentData;
import org.apache.fineract.client.models.GetClientsClientIdResponse;
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.AuditHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Erasure of a closed customer's personal data, end to end: a request, approval by a second user, and the customer as
 * the API shows it afterwards; and what blocks a request (an open customer, a legal hold). The retention period is set
 * to 0 years for the run, so a customer closed today can be erased.
 */
public class ClientErasureIntegrationTest extends FeignIntegrationTest {

    private static final String RETENTION = "privacy-retention-years";
    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.US);

    private GlobalConfigurationPropertyData retention;

    /** The erasure endpoints with a body (the generated client sends none). */
    @Headers({ "Content-Type: application/json", "Accept: application/json" })
    interface ErasureApi {

        @RequestLine("POST /v1/privacy/erasure/clients/{clientId}?command=request")
        Map<String, Object> request(@Param("clientId") Long clientId, String body);

        @RequestLine("POST /v1/privacy/erasure/requests/{erasureId}?command={command}")
        Map<String, Object> decide(@Param("erasureId") Long erasureId, @Param("command") String command, String body);

        @RequestLine("POST /v1/privacy/erasure/clients/{clientId}/legalhold")
        Map<String, Object> legalHold(@Param("clientId") Long clientId, String body);

        @RequestLine("GET /v1/privacy/erasure/clients/{clientId}")
        Map<String, Object> status(@Param("clientId") Long clientId);
    }

    @BeforeAll
    void noRetentionPeriod() {
        retention = ok(() -> fineractClient().globalConfiguration().retrieveOneByName(RETENTION));
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(RETENTION,
                new PutGlobalConfigurationsRequest().enabled(true).value(0L)));
    }

    @AfterAll
    void restoreRetentionPeriod() {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(RETENTION,
                new PutGlobalConfigurationsRequest().enabled(retention.getEnabled()).value(retention.getValue())));
    }

    private ErasureApi erasure(final FineractFeignClient client) {
        return client.create(ErasureApi.class);
    }

    private Long openCustomer() {
        return MicropayClientHelper
                .createClient(ClientRequestBuilders.defaultClient().mobileNo(Utils.randomStringGenerator("0772", 6, "0123456789")))
                .getClientId();
    }

    private Long closedCustomer() {
        final Long clientId = openCustomer();
        new FeignClientHelper(fineractClient()).closeClient(clientId, Utils.getLocalDateOfTenant().format(DATE));
        return clientId;
    }

    /** A user at head office who may approve and reject erasures, and nothing else. */
    private FineractFeignClient approver() {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("ERASURE_", 8)).description("Erasure approver")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, new PutRolesRoleIdPermissionsRequest()
                .putPermissionsItem("APPROVE_PRIVACYERASURE", true).putPermissionsItem("REJECT_PRIVACYERASURE", true)));
        final String username = Utils.uniqueRandomStringGenerator("approver_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Erasure")
                        .lastname("Approver").email(username + "@test.example.org").officeId(1L).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }

    private static long id(final Map<String, Object> result, final String key) {
        return ((Number) result.get(key)).longValue();
    }

    @SuppressWarnings("unchecked")
    private List<String> blocks(final Long clientId) {
        final List<Map<String, Object>> blocks = (List<Map<String, Object>>) erasure(fineractClient()).status(clientId).get("blocks");
        return blocks.stream().map(b -> (String) b.get("code")).toList();
    }

    @Test
    void closedCustomerIsErasedOnceASecondUserApproves() {
        final Long clientId = closedCustomer();
        assertThat(ok(() -> fineractClient().clientIdentifier().retrieveAllClientIdentifiers(clientId))).isNotEmpty();
        Assertions.assertThat(blocks(clientId)).isEmpty();

        final Map<String, Object> requested = erasure(fineractClient()).request(clientId, "{\"reason\":\"Customer asked\"}");
        final long erasureId = id(requested, "resourceId");

        final CallFailedRuntimeException sameUser = fail(() -> erasure(fineractClient()).decide(erasureId, "approve", "{}"));
        assertThat(sameUser.getStatus()).isEqualTo(403);
        assertThat(sameUser.getResponseBody()).contains("error.msg.privacy.erasure.same.user");

        erasure(approver()).decide(erasureId, "approve", "{\"note\":\"Checked\"}");

        final GetClientsClientIdResponse erased = ok(() -> fineractClient().clients().retrieveOneClient(clientId, Boolean.FALSE));
        assertThat(erased.getDisplayName()).isEqualTo("Erased client " + clientId);
        assertThat(erased.getMobileNo()).isNull();
        assertThat(erased.getExternalId()).isNull();
        assertThat(ok(() -> fineractClient().clientIdentifier().retrieveAllClientIdentifiers(clientId))).isEmpty();
        Assertions.assertThat(blocks(clientId)).containsExactly("ERASED");

        final CallFailedRuntimeException again = fail(() -> erasure(approver()).decide(erasureId, "approve", "{}"));
        assertThat(again.getResponseBody()).contains("error.msg.privacy.erasure.not.requested");
    }

    @Test
    void documentsStayAndTheAuditTrailLosesThePerson() {
        final String firstname = Utils.uniqueRandomStringGenerator("Quill", 8);
        final Long clientId = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().firstname(firstname)).getClientId();
        final Long identifierId = ok(() -> fineractClient().clientIdentifier().retrieveAllClientIdentifiers(clientId)).get(0).getId();
        final Long own = upload("clients", clientId);
        final Long scan = upload("client_identifiers", identifierId);
        assertThat(created(clientId)).contains(firstname);
        new FeignClientHelper(fineractClient()).closeClient(clientId, Utils.getLocalDateOfTenant().format(DATE));

        final Map<String, Object> requested = erasure(fineractClient()).request(clientId, "{\"reason\":\"Customer asked\"}");
        erasure(approver()).decide(id(requested, "resourceId"), "approve", "{}");

        Assertions.assertThat(ok(() -> fineractClient().documentsFixed().retrieveAllDocuments("clients", clientId)))
                .extracting(DocumentData::getId).containsExactlyInAnyOrder(own, scan);
        assertThat(created(clientId)).contains("[Erased]").doesNotContain(firstname);
    }

    private Long upload(final String entity, final Long entityId) {
        final MultipartData file = new MultipartData()
                .addFile("file", "scan.pdf", "%PDF-1.4 test".getBytes(StandardCharsets.UTF_8), "application/pdf").addText("name", "Scan");
        return ok(() -> fineractClient().documentsFixed().createDocument(entity, entityId, file)).getResourceId();
    }

    /** The request that created the customer, as the audit trail shows it. */
    private String created(final Long clientId) {
        final Long auditId = AuditHelper.getAuditDetails(clientId.intValue(), "CREATE", "CLIENT").get(0).getId();
        return ok(() -> fineractClient().audits().retrieveAuditEntry(auditId)).getCommandAsJson();
    }

    @Test
    void openCustomerCannotBeErased() {
        final Long clientId = openCustomer();

        Assertions.assertThat(blocks(clientId)).contains("NOT_CLOSED");
        final CallFailedRuntimeException refused = fail(
                () -> erasure(fineractClient()).request(clientId, "{\"reason\":\"Customer asked\"}"));

        assertThat(refused.getStatus()).isEqualTo(403);
        assertThat(refused.getResponseBody()).contains("error.msg.privacy.erasure.blocked");
    }

    @Test
    void legalHoldBlocksErasureUntilReleased() {
        final Long clientId = closedCustomer();
        erasure(fineractClient()).legalHold(clientId, "{\"active\":true,\"reason\":\"Court order 12/2026\"}");

        Assertions.assertThat(blocks(clientId)).containsExactly("LEGAL_HOLD");
        final CallFailedRuntimeException refused = fail(
                () -> erasure(fineractClient()).request(clientId, "{\"reason\":\"Customer asked\"}"));
        assertThat(refused.getResponseBody()).contains("LEGAL_HOLD");

        erasure(fineractClient()).legalHold(clientId, "{\"active\":false,\"reason\":\"Order lifted\"}");

        Assertions.assertThat(blocks(clientId)).isEmpty();
        Assertions.assertThat(erasure(fineractClient()).request(clientId, "{\"reason\":\"Customer asked\"}")).containsKey("resourceId");
    }
}
