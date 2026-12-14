/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.audit;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayFeignClientHelper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.AuditsApi;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostOfficesResponse;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.MicropayConfigurationNames;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies Micropay organization-wide audit view: a branch auditor can view audit trails from other branches when the
 * institution toggle and VIEW_ORGANIZATION_AUDIT permission are enabled.
 */
public class OrganizationWideAuditViewIntegrationTest extends FeignIntegrationTest {

    private static final String ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW = MicropayConfigurationNames.ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW;
    private static final String VIEW_ORGANIZATION_AUDIT_PERMISSION = MicropayConfigurationNames.VIEW_ORGANIZATION_AUDIT_PERMISSION;
    private static final String AUDITOR_PASSWORD = "A1b2c3d4e5f$";
    private static final LocalDate OFFICE_OPENING_DATE = LocalDate.of(2007, 7, 1);

    private FeignOfficeHelper officeHelper;
    private MicropayFeignClientHelper clientHelper;

    @BeforeAll
    void requireOrganizationWideAuditConfig() {
        ensureOrganizationWideAuditViewConfigPresent();
    }

    @BeforeEach
    void setup() {
        officeHelper = new FeignOfficeHelper(fineractClient());
        clientHelper = new MicropayFeignClientHelper(fineractClient());
        disableOrganizationWideAuditView();
    }

    @Test
    void branchAuditorCannotSeeOtherBranchClientAuditWithoutOrgWidePermission() {
        final PostOfficesResponse branchA = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final PostOfficesResponse branchB = officeHelper.createOffice(OFFICE_OPENING_DATE);

        final PostClientsResponse branchBClient = createClientAtOffice(branchB.getOfficeId());

        final FineractFeignClient branchAuditor = createAuditorClient(branchA.getOfficeId(), Map.of("READ_AUDIT", true));

        final JsonArray audits = fetchClientCreateAudits(branchAuditor, branchBClient.getClientId());
        assertThat(audits.size()).isZero();
    }

    @Test
    void branchAuditorCanSeeOtherBranchClientAuditWithOrgWidePermission() {
        final PostOfficesResponse branchA = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final PostOfficesResponse branchB = officeHelper.createOffice(OFFICE_OPENING_DATE);

        final PostClientsResponse branchBClient = createClientAtOffice(branchB.getOfficeId());

        enableOrganizationWideAuditView();

        final FineractFeignClient branchAuditor = createAuditorClient(branchA.getOfficeId(),
                Map.of("READ_AUDIT", true, VIEW_ORGANIZATION_AUDIT_PERMISSION, true));

        final JsonArray audits = fetchClientCreateAudits(branchAuditor, branchBClient.getClientId());
        assertThat(audits.size()).isEqualTo(1);
        assertThat(audits.get(0).getAsJsonObject().get("resourceId").getAsLong()).isEqualTo(branchBClient.getClientId());
    }

    private PostClientsResponse createClientAtOffice(final Long officeId) {
        final PostClientsRequest clientRequest = ClientRequestBuilders.defaultClient();
        clientRequest.setOfficeId(officeId);
        return clientHelper.createClient(clientRequest);
    }

    private FineractFeignClient createAuditorClient(final Long branchOfficeId, final Map<String, Boolean> permissions) {
        final String roleName = Utils.uniqueRandomStringGenerator("AUDIT_ROLE_", 10);
        final Long roleId = ok(
                () -> fineractClient().roles().createRole(new PostRolesRequest().name(roleName).description("Audit test role")))
                .getResourceId();

        final PutRolesRoleIdPermissionsRequest permissionsRequest = new PutRolesRoleIdPermissionsRequest();
        permissions.forEach(permissionsRequest::putPermissionsItem);
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, permissionsRequest));

        final String username = Utils.uniqueRandomStringGenerator("auditor_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(AUDITOR_PASSWORD).repeatPassword(AUDITOR_PASSWORD)
                        .firstname("Branch").lastname("Auditor").email(username + "@test.example.org").officeId(branchOfficeId)
                        .roles(List.of(roleId)).sendPasswordToEmail(false)));

        return FineractFeignClientHelper.createNewFineractFeignClient(username, AUDITOR_PASSWORD);
    }

    private JsonArray fetchClientCreateAudits(final FineractFeignClient auditor, final Long clientId) {
        final String audits = ok(() -> auditor.audits().retrieveAuditEntries(
                new AuditsApi.RetrieveAuditEntriesQueryParams().entityName("CLIENT").resourceId(clientId).actionName("CREATE")));
        return JsonParser.parseString(audits).getAsJsonArray();
    }

    private void ensureOrganizationWideAuditViewConfigPresent() {
        try {
            ok(() -> fineractClient().globalConfiguration().retrieveOneByName(ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW));
        } catch (CallFailedRuntimeException e) {
            if (e.getStatus() == 404) {
                throw new AssertionError("Micropay configuration '" + ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW
                        + "' was not found. Ensure tenant migration 3076 has been applied.", e);
            }
            throw new AssertionError("Could not read '" + ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW + "' (HTTP " + e.getStatus() + ").", e);
        }
    }

    private void enableOrganizationWideAuditView() {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW,
                new PutGlobalConfigurationsRequest().enabled(true)));
    }

    private void disableOrganizationWideAuditView() {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW,
                new PutGlobalConfigurationsRequest().enabled(false)));
    }
}
