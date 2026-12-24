/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.interbranch;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import com.micropay.fineract.integrationtests.MicropayFeignClientHelper;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AddressData;
import org.apache.fineract.client.models.ClientAddressRequest;
import org.apache.fineract.client.models.ClientFamilyMembersData;
import org.apache.fineract.client.models.FamilyMemberCreateRequest;
import org.apache.fineract.client.models.FamilyMemberUpdateRequest;
import org.apache.fineract.client.models.GetClientsClientIdResponse;
import org.apache.fineract.client.models.GlobalConfigurationPropertyData;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostCodeValuesDataRequest;
import org.apache.fineract.client.models.PostOfficesResponse;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.infrastructure.interbranch.api.CrossBranchServicingConstants;
import org.apache.fineract.integrationtests.ConfigProperties;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies Micropay cross-branch client visibility: a cashier at branch A can view a client whose home office is branch
 * B when cross-branch servicing is enabled and the user has the view permission.
 */
public class CrossBranchClientVisibilityIntegrationTest extends FeignIntegrationTest {

    private static final String CASHIER_PASSWORD = "A1b2c3d4e5f$";
    private static final LocalDate OFFICE_OPENING_DATE = LocalDate.of(2007, 7, 1);

    private FeignOfficeHelper officeHelper;
    private MicropayFeignClientHelper clientHelper;

    @BeforeAll
    void requireFineractServerAndCrossBranchConfig() {
        try {
            ok(() -> fineractClient().offices().retrieveOffice(FeignOfficeHelper.HEAD_OFFICE_ID));
        } catch (CallFailedRuntimeException e) {
            throw new AssertionError("Fineract API is not available at " + backendApiUrl() + " (HTTP " + e.getStatus() + "). "
                    + "Run without -PcargoDisabled so Gradle starts Tomcat, or start your own instance and set BACKEND_PROTOCOL, "
                    + "BACKEND_HOST, BACKEND_PORT to match (default https://localhost:8443/fineract-provider/api/).", e);
        }
        ensureCrossBranchServicingEnabled();
    }

    @BeforeEach
    void setup() {
        officeHelper = new FeignOfficeHelper(fineractClient());
        clientHelper = new MicropayFeignClientHelper(fineractClient());
    }

    @Test
    void cashierAtBranchACanViewClientAtBranchBWithCrossBranchPermission() {
        final PostOfficesResponse branchA = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final PostOfficesResponse branchB = officeHelper.createOffice(OFFICE_OPENING_DATE);

        final PostClientsResponse branchBClient = createClientAtOffice(branchB.getOfficeId());

        final FineractFeignClient cashierClient = createCashierClient(branchA.getOfficeId(),
                Map.of("READ_CLIENT", true, CrossBranchServicingConstants.VIEW_OTHER_BRANCH_CLIENT_PERMISSION, true));

        final GetClientsClientIdResponse retrieved = ok(
                () -> cashierClient.clients().retrieveOneClient(branchBClient.getClientId(), Boolean.FALSE));

        assertThat(retrieved.getId()).isEqualTo(branchBClient.getClientId());
        assertThat(retrieved.getOfficeId()).isEqualTo(branchB.getOfficeId());
    }

    @Test
    void cashierAtBranchACannotViewBranchBClientWithoutViewOtherBranchPermission() {
        final PostOfficesResponse branchA = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final PostOfficesResponse branchB = officeHelper.createOffice(OFFICE_OPENING_DATE);

        final PostClientsResponse branchBClient = createClientAtOffice(branchB.getOfficeId());

        final FineractFeignClient cashierClient = createCashierClient(branchA.getOfficeId(), Map.of("READ_CLIENT", true));

        final CallFailedRuntimeException failure = fail(
                () -> cashierClient.clients().retrieveOneClient(branchBClient.getClientId(), Boolean.FALSE));

        assertThat(failure.getStatus()).isEqualTo(404);
    }

    @Test
    void familyAndAddressesOfAnotherBranchFollowTheClient() {
        final PostOfficesResponse branchA = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final PostOfficesResponse branchB = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final Long clientId = createClientAtOffice(branchB.getOfficeId()).getClientId();
        final Map<String, Boolean> readOnly = Map.of("READ_CLIENT", true, "READ_FamilyMembers", true, "READ_Address", true);
        final Map<String, Boolean> readOtherBranches = new HashMap<>(readOnly);
        readOtherBranches.put(CrossBranchServicingConstants.VIEW_OTHER_BRANCH_CLIENT_PERMISSION, true);

        final FineractFeignClient sameBranch = createCashierClient(branchB.getOfficeId(), readOnly);
        assertThat(ok(() -> sameBranch.clientFamilyMember().retrieveAllClientFamilyMembers(clientId))).isEmpty();
        assertThat(ok(() -> sameBranch.clientsAddress().retrieveAllClientAddresses(clientId, Map.of()))).isEmpty();

        final FineractFeignClient crossBranch = createCashierClient(branchA.getOfficeId(), readOtherBranches);
        assertThat(ok(() -> crossBranch.clientFamilyMember().retrieveAllClientFamilyMembers(clientId))).isEmpty();
        assertThat(ok(() -> crossBranch.clientsAddress().retrieveAllClientAddresses(clientId, Map.of()))).isEmpty();

        final FineractFeignClient otherBranch = createCashierClient(branchA.getOfficeId(), readOnly);
        assertThat(fail(() -> otherBranch.clientFamilyMember().retrieveAllClientFamilyMembers(clientId)).getStatus()).isEqualTo(404);
        assertThat(fail(() -> otherBranch.clientsAddress().retrieveAllClientAddresses(clientId, Map.of())).getStatus()).isEqualTo(404);
    }

    @Test
    void familyAndAddressesCanBeChangedOnlyFromTheClientsOwnBranch() {
        final PostOfficesResponse branchA = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final PostOfficesResponse branchB = officeHelper.createOffice(OFFICE_OPENING_DATE);
        final Long clientId = createClientAtOffice(branchB.getOfficeId()).getClientId();
        final Long relationshipId = createCodeValue("RELATIONSHIP");
        final Long addressTypeId = createCodeValue("ADDRESS_TYPE");
        final Map<String, Boolean> permissions = Map.of("READ_CLIENT", true, "CREATE_FAMILYMEMBERS", true, "UPDATE_FAMILYMEMBERS", true,
                "DELETE_FAMILYMEMBERS", true, "CREATE_ADDRESS", true, "UPDATE_ADDRESS", true,
                CrossBranchServicingConstants.VIEW_OTHER_BRANCH_CLIENT_PERMISSION, true);
        final FineractFeignClient own = createCashierClient(branchB.getOfficeId(), permissions);
        final FineractFeignClient other = createCashierClient(branchA.getOfficeId(), permissions);
        final FamilyMemberCreateRequest member = new FamilyMemberCreateRequest().firstName("Ada").lastName("Lovelace")
                .relationshipId(relationshipId);
        final FamilyMemberUpdateRequest rename = new FamilyMemberUpdateRequest().firstName("Augusta");
        final ClientAddressRequest address = new ClientAddressRequest().addressLine1("Plot 1").street("Kampala Road").city("Kampala");

        final Long memberId = ok(() -> own.clientFamilyMember().createClientFamilyMember(clientId, member)).getResourceId();
        final Long addressId = ok(() -> own.clientsAddress().createClientAddress(clientId, address, addressTypeId)).getResourceId();
        final ClientAddressRequest move = new ClientAddressRequest().addressId(addressId).city("Entebbe");

        assertThat(fail(() -> other.clientFamilyMember().createClientFamilyMember(clientId, member)).getStatus()).isEqualTo(403);
        assertThat(fail(() -> other.clientFamilyMember().updateClientFamilyMember(memberId, clientId, rename)).getStatus()).isEqualTo(403);
        assertThat(fail(() -> other.clientFamilyMember().deleteClientFamilyMember(memberId, clientId)).getStatus()).isEqualTo(403);
        assertThat(fail(() -> other.clientsAddress().createClientAddress(clientId, address, addressTypeId)).getStatus()).isEqualTo(403);
        assertThat(fail(() -> other.clientsAddress().updateClientAddress(clientId, move)).getStatus()).isEqualTo(403);
        assertThat(ok(() -> fineractClient().clientFamilyMember().retrieveAllClientFamilyMembers(clientId)).stream()
                .map(ClientFamilyMembersData::getFirstName).toList()).isEqualTo(List.of("Ada"));
        assertThat(cities(clientId)).isEqualTo(List.of("Kampala"));

        ok(() -> own.clientFamilyMember().updateClientFamilyMember(memberId, clientId, rename));
        ok(() -> own.clientsAddress().updateClientAddress(clientId, move));
        assertThat(cities(clientId)).isEqualTo(List.of("Entebbe"));
        ok(() -> own.clientFamilyMember().deleteClientFamilyMember(memberId, clientId));
        assertThat(ok(() -> fineractClient().clientFamilyMember().retrieveAllClientFamilyMembers(clientId))).isEmpty();
    }

    private List<String> cities(final Long clientId) {
        return ok(() -> fineractClient().clientsAddress().retrieveAllClientAddresses(clientId, Map.of())).stream().map(AddressData::getCity)
                .toList();
    }

    private Long createCodeValue(final String codeName) {
        return ok(() -> fineractClient().codeValues().createCodeValueByCodeName(codeName,
                new PostCodeValuesDataRequest().name(Utils.uniqueRandomStringGenerator("IT_", 8)).position(1).isActive(true)))
                .getSubResourceId();
    }

    private PostClientsResponse createClientAtOffice(final Long officeId) {
        final PostClientsRequest clientRequest = ClientRequestBuilders.defaultClient();
        clientRequest.setOfficeId(officeId);
        return clientHelper.createClient(clientRequest);
    }

    private FineractFeignClient createCashierClient(final Long branchOfficeId, final Map<String, Boolean> permissions) {
        final String roleName = Utils.uniqueRandomStringGenerator("TEST_ROLE_", 10);
        final Long roleId = ok(
                () -> fineractClient().roles().createRole(new PostRolesRequest().name(roleName).description("Cross-branch test role")))
                .getResourceId();

        final PutRolesRoleIdPermissionsRequest permissionsRequest = new PutRolesRoleIdPermissionsRequest();
        permissions.forEach(permissionsRequest::putPermissionsItem);
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, permissionsRequest));

        final String cashierUsername = Utils.uniqueRandomStringGenerator("cashier_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(cashierUsername).password(CASHIER_PASSWORD).repeatPassword(CASHIER_PASSWORD)
                        .firstname("Branch").lastname("Cashier").email(cashierUsername + "@test.example.org").officeId(branchOfficeId)
                        .roles(List.of(roleId)).sendPasswordToEmail(false)));

        return FineractFeignClientHelper.createNewFineractFeignClient(cashierUsername, CASHIER_PASSWORD);
    }

    private void ensureCrossBranchServicingEnabled() {
        final String name = CrossBranchServicingConstants.ENABLE_CROSS_BRANCH_SERVICING;
        final GlobalConfigurationPropertyData config;
        try {
            config = ok(() -> fineractClient().globalConfiguration().retrieveOneByName(name));
        } catch (CallFailedRuntimeException e) {
            if (e.getStatus() == 404) {
                throw new AssertionError(
                        "Micropay configuration '" + name + "' was not found. Ensure tenant migrations 3042 and 3055 have been applied.",
                        e);
            }
            throw new AssertionError("Could not read '" + name + "' (HTTP " + e.getStatus() + ").", e);
        }
        if (!Boolean.TRUE.equals(config.getEnabled())) {
            ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(name,
                    new PutGlobalConfigurationsRequest().enabled(true)));
        }
    }

    private static String backendApiUrl() {
        return ConfigProperties.Backend.PROTOCOL + "://" + ConfigProperties.Backend.HOST + ":" + ConfigProperties.Backend.PORT
                + "/fineract-provider/api/";
    }
}
