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

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.AuditData;
import org.apache.fineract.client.models.GetUsersResponse;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutPermissionsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.PutUsersUserIdRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** With users under maker-checker, an IT administrator can neither create a user nor take one over alone. */
public class UserApprovalIntegrationTest extends FeignIntegrationTest {

    private static final String MAKER_CHECKER = "maker-checker";
    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String OTHER_PASSWORD = "Zz9y8x7w6v5$";

    private Boolean makerCheckerBefore;
    private Long ordinaryRole;
    private FineractFeignClient itAdministrator;
    private FineractFeignClient approver;

    @BeforeAll
    void putUsersUnderMakerChecker() {
        ordinaryRole = role("READ_CLIENT");
        itAdministrator = userWith("CREATE_USER", "UPDATE_USER", "READ_USER");
        approver = userWith("CREATE_USER_CHECKER", "UPDATE_USER_CHECKER", "READ_USER");
        makerCheckerBefore = ok(() -> fineractClient().globalConfiguration().retrieveOneByName(MAKER_CHECKER)).getEnabled();
        makerChecker(true, true);
    }

    @AfterAll
    void restore() {
        makerChecker(makerCheckerBefore, false);
    }

    @Test
    void aNewUserExistsOnlyAfterApproval() {
        final String username = username();
        ok(() -> itAdministrator.users().createUser(withoutPassword(username)));
        final Long request = pending("CREATE");
        assertThat(exists(username)).isFalse();
        // 400 for approving their own request, or 403 without the checker permission if enable-same-maker-checker is on
        assertThat(fail(() -> decide(itAdministrator, request, "approve")).getStatus()).isIn(400, 403);
        assertThat(exists(username)).isFalse();

        ok(() -> decide(approver, request, "approve"));
        assertThat(exists(username)).isTrue();
    }

    @Test
    void aRejectedUserIsNeverCreated() {
        final String username = username();
        ok(() -> itAdministrator.users().createUser(withoutPassword(username)));

        ok(() -> decide(approver, pending("CREATE"), "reject"));
        assertThat(exists(username)).isFalse();
    }

    @Test
    void anAdministratorCannotChooseSomeoneElsesPassword() {
        final String username = username();
        final Long userId = createDirectly(username, ordinaryRole);

        assertThat(fail(() -> itAdministrator.users().createUser(withPassword(username(), ordinaryRole))).getStatus()).isEqualTo(403);
        assertThat(fail(() -> itAdministrator.users().updateUser(userId, newPassword())).getStatus()).isEqualTo(403);
        assertThat(exists(username)).isTrue();
    }

    @Test
    void aChangeOfEmailWaitsForApproval() {
        final Long userId = createDirectly(username(), ordinaryRole);
        final String before = email(userId);

        ok(() -> itAdministrator.users().updateUser(userId, new PutUsersUserIdRequest().email("changed@test.example.org")));
        assertThat(email(userId)).isEqualTo(before);

        ok(() -> decide(approver, pending("UPDATE"), "approve"));
        assertThat(email(userId)).isEqualTo("changed@test.example.org");
    }

    @Test
    void everyoneStillChangesTheirOwnPassword() {
        final String username = username();
        final Long userId = createDirectly(username, role("READ_USER"));

        ok(() -> client(username, PASSWORD).users().updateUser(userId, newPassword()));
        ok(() -> client(username, OTHER_PASSWORD).users().retrieveOneUser(userId));
    }

    private static Object decide(final FineractFeignClient user, final Long request, final String decision) {
        return user.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(request, decision);
    }

    private Long pending(final String action) {
        return ok(() -> fineractClient().makerCheckerOr4EyeFunctionality()
                .retrieveCommandsUniversal(Map.of("actionName", action, "entityName", "USER"))).stream().map(AuditData::getId)
                .max(Comparator.naturalOrder()).orElseThrow();
    }

    private boolean exists(final String username) {
        return ok(() -> fineractClient().users().retrieveAllUsers()).stream().map(GetUsersResponse::getUsername).anyMatch(username::equals);
    }

    private String email(final Long userId) {
        return ok(() -> fineractClient().users().retrieveOneUser(userId)).getEmail();
    }

    private void makerChecker(final Boolean enabled, final boolean forUsers) {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(MAKER_CHECKER,
                new PutGlobalConfigurationsRequest().enabled(enabled)));
        ok(() -> fineractClient().permissions().updatePermissions(
                new PutPermissionsRequest().putPermissionsItem("CREATE_USER", forUsers).putPermissionsItem("UPDATE_USER", forUsers)));
    }

    private FineractFeignClient userWith(final String... permissions) {
        final String username = username();
        createDirectly(username, role(permissions));
        return client(username, PASSWORD);
    }

    /** Created by the super user, who is not subject to maker-checker. */
    private Long createDirectly(final String username, final Long roleId) {
        return ok(() -> fineractClient().users().createUser(withPassword(username, roleId))).getResourceId();
    }

    private Long role(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("APPROVAL_", 8)).description("Approval test")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest granted = new PutRolesRoleIdPermissionsRequest();
        for (final String permission : permissions) {
            granted.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, granted));
        return roleId;
    }

    private static FineractFeignClient client(final String username, final String password) {
        return FineractFeignClientHelper.createNewFineractFeignClient(username, password);
    }

    private static String username() {
        return Utils.uniqueRandomStringGenerator("approval_", 8);
    }

    private static PutUsersUserIdRequest newPassword() {
        return new PutUsersUserIdRequest().password(OTHER_PASSWORD).repeatPassword(OTHER_PASSWORD);
    }

    private PostUsersRequest withoutPassword(final String username) {
        return user(username, ordinaryRole).sendPasswordToEmail(true);
    }

    private static PostUsersRequest withPassword(final String username, final Long roleId) {
        return user(username, roleId).password(PASSWORD).repeatPassword(PASSWORD).sendPasswordToEmail(false);
    }

    private static PostUsersRequest user(final String username, final Long roleId) {
        return new PostUsersRequest().username(username).firstname("Approval").lastname("Tester").email(username + "@test.example.org")
                .officeId(1L).roles(List.of(roleId));
    }
}
