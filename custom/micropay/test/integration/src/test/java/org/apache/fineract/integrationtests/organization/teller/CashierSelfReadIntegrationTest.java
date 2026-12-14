/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.organization.teller;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TellerCashManagementApi.RetrieveAllCashiersForTellerQueryParams;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetPermissionsResponse;
import org.apache.fineract.client.models.GetTellersTellerIdCashiersCashierIdResponse;
import org.apache.fineract.client.models.GetTellersTellerIdCashiersResponse;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTellersRequest;
import org.apache.fineract.client.models.PostTellersTellerIdCashiersRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.StaffCreateRequest;
import org.apache.fineract.integrationtests.ConfigProperties;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.modules.FeignTestConstants;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.organisation.teller.api.TellerCashierAccessConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Verifies Micropay cashier self-read: users with {@code READ_MY_CASHIER} may view only their own cashier assignment;
 * users with {@code READ_TELLER} may view any cashier in scope.
 */
public class CashierSelfReadIntegrationTest extends FeignIntegrationTest {

    private static final String TEST_PASSWORD = "A1b2c3d4e5f$";
    private static final Long OFFICE_ID = FeignOfficeHelper.HEAD_OFFICE_ID;
    private static final int TELLER_STATUS_ACTIVE = 300;
    private static final LocalDate TELLER_START = LocalDate.of(2007, 7, 1);
    private static final LocalDate CASHIER_START = LocalDate.of(2020, 1, 1);
    private static final LocalDate CASHIER_END = LocalDate.of(2030, 12, 31);

    @BeforeAll
    void requireFineractServerAndCashierReadPermissions() {
        try {
            ok(() -> fineractClient().offices().retrieveOffice(OFFICE_ID));
        } catch (CallFailedRuntimeException e) {
            throw new AssertionError("Fineract API is not available at " + backendApiUrl() + " (HTTP " + e.getStatus() + "). "
                    + "Run without -PcargoDisabled so Gradle starts Tomcat, or start your own instance and set BACKEND_PROTOCOL, "
                    + "BACKEND_HOST, BACKEND_PORT to match (default https://localhost:8443/fineract-provider/api/).", e);
        }
        ensureCashierReadPermissionsExist();
    }

    @Test
    void readMyCashierUserCanViewOwnCashier() {
        final CashierFixture fixture = createCashierFixture();

        final FineractFeignClient tellerClient = createUserClient(fixture.ownStaffId(),
                Map.of(TellerCashierAccessConstants.READ_MY_CASHIER_PERMISSION, true));

        final GetTellersTellerIdCashiersCashierIdResponse cashier = ok(
                () -> tellerClient.tellerCashManagement().retrieveOneCashierForTeller(fixture.tellerId(), fixture.ownCashierId()));

        assertThat(cashier.getId()).isEqualTo(fixture.ownCashierId());
        assertThat(cashier.getStaffId()).isEqualTo(fixture.ownStaffId());
    }

    @Test
    void readMyCashierUserGets404ForOtherStaffCashier() {
        final CashierFixture fixture = createCashierFixture();

        final FineractFeignClient tellerClient = createUserClient(fixture.ownStaffId(),
                Map.of(TellerCashierAccessConstants.READ_MY_CASHIER_PERMISSION, true));

        final CallFailedRuntimeException failure = fail(
                () -> tellerClient.tellerCashManagement().retrieveOneCashierForTeller(fixture.tellerId(), fixture.otherCashierId()));

        assertThat(failure.getStatus()).isEqualTo(404);
    }

    @Test
    void readMyCashierUserSeesOnlyOwnCashierInList() {
        final CashierFixture fixture = createCashierFixture();

        final FineractFeignClient tellerClient = createUserClient(fixture.ownStaffId(),
                Map.of(TellerCashierAccessConstants.READ_MY_CASHIER_PERMISSION, true));

        final GetTellersTellerIdCashiersResponse cashiers = ok(() -> tellerClient.tellerCashManagement()
                .retrieveAllCashiersForTeller(fixture.tellerId(), new RetrieveAllCashiersForTellerQueryParams()));

        assertThat(cashiers.getCashiers()).hasSize(1);
        assertThat(cashiers.getCashiers().get(0).getId()).isEqualTo(fixture.ownCashierId());
        assertThat(cashiers.getCashiers().get(0).getStaffId()).isEqualTo(fixture.ownStaffId());
    }

    @Test
    void readTellerUserCanViewAnyCashier() {
        final CashierFixture fixture = createCashierFixture();

        final FineractFeignClient managerClient = createUserClient(fixture.ownStaffId(),
                Map.of(TellerCashierAccessConstants.READ_TELLER_PERMISSION, true));

        final GetTellersTellerIdCashiersCashierIdResponse ownCashier = ok(
                () -> managerClient.tellerCashManagement().retrieveOneCashierForTeller(fixture.tellerId(), fixture.ownCashierId()));
        final GetTellersTellerIdCashiersCashierIdResponse otherCashier = ok(
                () -> managerClient.tellerCashManagement().retrieveOneCashierForTeller(fixture.tellerId(), fixture.otherCashierId()));

        assertThat(ownCashier.getId()).isEqualTo(fixture.ownCashierId());
        assertThat(otherCashier.getId()).isEqualTo(fixture.otherCashierId());
    }

    @Test
    void userWithoutCashierReadPermissionGets403() {
        final CashierFixture fixture = createCashierFixture();

        final FineractFeignClient restrictedClient = createUserClient(fixture.ownStaffId(), Map.of("READ_CLIENT", true));

        // The URL rules (ApiAuthorizationRules) now refuse this before the service runs. That 403 has no Fineract JSON
        // body, so the Feign client raises a plain feign.FeignException that FeignCalls.fail does not wrap.
        final int status;
        try {
            status = fail(
                    () -> restrictedClient.tellerCashManagement().retrieveOneCashierForTeller(fixture.tellerId(), fixture.ownCashierId()))
                    .getStatus();
        } catch (final feign.FeignException e) {
            assertThat(e.status()).isEqualTo(403);
            return;
        }
        assertThat(status).isEqualTo(403);
    }

    private CashierFixture createCashierFixture() {
        final Long ownStaffId = createStaff();
        final Long otherStaffId = createStaff();
        final Long tellerId = createTeller();
        final Long ownCashierId = createCashier(tellerId, ownStaffId);
        final Long otherCashierId = createCashier(tellerId, otherStaffId);
        return new CashierFixture(tellerId, ownStaffId, otherStaffId, ownCashierId, otherCashierId);
    }

    private Long createStaff() {
        return ok(() -> fineractClient().staff()
                .createStaff(new StaffCreateRequest().officeId(OFFICE_ID).firstname(Utils.randomFirstNameGenerator())
                        .lastname(Utils.randomLastNameGenerator()).joiningDate(TELLER_START.toString())
                        .dateFormat(FeignTestConstants.ISO_DATE_PATTERN).locale(FeignTestConstants.LOCALE)))
                .getResourceId();
    }

    private Long createTeller() {
        return ok(() -> fineractClient().tellerCashManagement()
                .createTeller(new PostTellersRequest().officeId(OFFICE_ID).name(Utils.uniqueRandomStringGenerator("Teller_", 8))
                        .description("Cashier read test teller").startDate(TELLER_START).status(TELLER_STATUS_ACTIVE)
                        .dateFormat(FeignTestConstants.ISO_DATE_PATTERN).locale(FeignTestConstants.LOCALE)))
                .getResourceId();
    }

    private Long createCashier(final Long tellerId, final Long staffId) {
        ok(() -> fineractClient().tellerCashManagement().createCashierForTeller(tellerId,
                new PostTellersTellerIdCashiersRequest().staffId(staffId).startDate(CASHIER_START).endDate(CASHIER_END).isFullDay(true)
                        .description("Cashier read test").dateFormat(FeignTestConstants.ISO_DATE_PATTERN)
                        .locale(FeignTestConstants.LOCALE)));
        // POST /tellers/{id}/cashiers answers with resourceId = teller id and no subResourceId (the cashier id is only
        // assigned at flush), so resolve the new cashier through the admin list instead.
        final GetTellersTellerIdCashiersResponse cashiers = ok(() -> fineractClient().tellerCashManagement()
                .retrieveAllCashiersForTeller(tellerId, new RetrieveAllCashiersForTellerQueryParams()));
        return cashiers.getCashiers().stream().filter(c -> staffId.equals(c.getStaffId())).map(c -> c.getId()).findFirst()
                .orElseThrow(() -> new AssertionError("Cashier for staff " + staffId + " not found on teller " + tellerId));
    }

    private FineractFeignClient createUserClient(final Long staffId, final Map<String, Boolean> permissions) {
        final String roleName = Utils.uniqueRandomStringGenerator("CASHIER_ROLE_", 10);
        final Long roleId = ok(
                () -> fineractClient().roles().createRole(new PostRolesRequest().name(roleName).description("Cashier read test role")))
                .getResourceId();

        final PutRolesRoleIdPermissionsRequest permissionsRequest = new PutRolesRoleIdPermissionsRequest();
        permissions.forEach(permissionsRequest::putPermissionsItem);
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, permissionsRequest));

        final String username = Utils.uniqueRandomStringGenerator("teller_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(TEST_PASSWORD).repeatPassword(TEST_PASSWORD)
                        .firstname("Test").lastname("Teller").email(username + "@test.example.org").officeId(OFFICE_ID).staffId(staffId)
                        .roles(List.of(roleId)).sendPasswordToEmail(false)));

        return FineractFeignClientHelper.createNewFineractFeignClient(username, TEST_PASSWORD);
    }

    private void ensureCashierReadPermissionsExist() {
        final List<GetPermissionsResponse> permissions = ok(() -> fineractClient().permissions().retrieveAllPermissions());
        final boolean hasReadMyCashier = permissions.stream()
                .anyMatch(p -> TellerCashierAccessConstants.READ_MY_CASHIER_PERMISSION.equals(p.getCode()));
        final boolean hasReadTeller = permissions.stream()
                .anyMatch(p -> TellerCashierAccessConstants.READ_TELLER_PERMISSION.equals(p.getCode()));
        if (!hasReadMyCashier || !hasReadTeller) {
            throw new AssertionError("Micropay cashier read permissions were not found. Ensure tenant migration 3058 has been applied.");
        }
    }

    private static String backendApiUrl() {
        return ConfigProperties.Backend.PROTOCOL + "://" + ConfigProperties.Backend.HOST + ":" + ConfigProperties.Backend.PORT
                + "/fineract-provider/api/";
    }

    private record CashierFixture(Long tellerId, Long ownStaffId, Long otherStaffId, Long ownCashierId, Long otherCashierId) {
    }
}
