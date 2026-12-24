/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.security;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.PutUsersUserIdRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * An IT administrator hands out ordinary access they do not have, within their own offices, but cannot reach full
 * access.
 */
public class UserAccessRulesIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final Long SUPER_USER_ROLE = 1L;

    private Long branch;
    private Long otherBranch;
    private Long itRole;
    private Long ordinaryRole;
    private FineractFeignClient itAdministrator;

    @BeforeAll
    void createItAdministrator() {
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        branch = offices.createOffice(LocalDate.of(2020, 1, 1)).getOfficeId();
        otherBranch = offices.createOffice(LocalDate.of(2020, 1, 1)).getOfficeId();
        itRole = role("CREATE_USER", "UPDATE_USER", "DELETE_USER", "RESETTOTP_USER", "READ_USER", "PERMISSIONS_ROLE", "READ_ROLE");
        ordinaryRole = role("READ_CLIENT");
        final String username = username();
        ok(() -> fineractClient().users().createUser(user(username, branch, itRole)));
        itAdministrator = FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }

    @Test
    void ordinaryAccessCanBeHandedOutInTheOwnBranch() {
        final Long userId = ok(() -> itAdministrator.users().createUser(user(username(), branch, ordinaryRole))).getResourceId();
        final Long loanRole = role("READ_LOAN");

        ok(() -> itAdministrator.roles().updateRolePermissions(loanRole, granting("APPROVE_LOAN")));
        ok(() -> itAdministrator.users().updateUser(userId, new PutUsersUserIdRequest().roles(List.of(loanRole))));
        ok(() -> itAdministrator.users().deleteUser(userId));
    }

    @Test
    void anotherBranchsUsersAreOutOfReach() {
        final Long userId = ok(() -> fineractClient().users().createUser(user(username(), otherBranch, ordinaryRole))).getResourceId();

        assertThat(fail(() -> itAdministrator.users().updateUser(userId, newPassword())).getStatus()).isEqualTo(404);
        assertThat(fail(() -> itAdministrator.users().deleteUser(userId)).getStatus()).isEqualTo(404);
        assertThat(fail(() -> itAdministrator.users().createUser(user(username(), otherBranch, ordinaryRole))).getStatus()).isEqualTo(403);
    }

    @Test
    void protectedRolesAndTheirUsersAreOutOfReach() {
        final Long colleague = ok(() -> fineractClient().users().createUser(user(username(), branch, itRole))).getResourceId();

        assertThat(fail(() -> itAdministrator.users().createUser(user(username(), branch, SUPER_USER_ROLE))).getStatus()).isEqualTo(403);
        assertThat(fail(() -> itAdministrator.users().createUser(user(username(), branch, itRole))).getStatus()).isEqualTo(403);
        assertThat(fail(() -> itAdministrator.users().updateUser(colleague, newPassword())).getStatus()).isEqualTo(403);
        assertThat(fail(() -> itAdministrator.roles().updateRolePermissions(itRole, granting("APPROVE_LOAN"))).getStatus()).isEqualTo(403);
        assertThat(fail(() -> itAdministrator.roles().updateRolePermissions(ordinaryRole, granting("ALL_FUNCTIONS"))).getStatus())
                .isEqualTo(403);
    }

    private Long role(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("ACCESS_", 8)).description("Access rules test")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, granting(permissions)));
        return roleId;
    }

    private static PutRolesRoleIdPermissionsRequest granting(final String... permissions) {
        final PutRolesRoleIdPermissionsRequest request = new PutRolesRoleIdPermissionsRequest();
        for (final String permission : permissions) {
            request.putPermissionsItem(permission, true);
        }
        return request;
    }

    private static String username() {
        return Utils.uniqueRandomStringGenerator("access_", 8);
    }

    private static PutUsersUserIdRequest newPassword() {
        return new PutUsersUserIdRequest().password("Zz9y8x7w6v5$").repeatPassword("Zz9y8x7w6v5$");
    }

    private static PostUsersRequest user(final String username, final Long officeId, final Long roleId) {
        return new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Access").lastname("Tester")
                .email(username + "@test.example.org").officeId(officeId).roles(List.of(roleId)).sendPasswordToEmail(false);
    }
}
