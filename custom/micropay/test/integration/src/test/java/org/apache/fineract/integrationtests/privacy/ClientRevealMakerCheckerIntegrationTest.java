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

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fineract.integrationtests.MicropayClientHelper;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.AuditData;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutPermissionsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** With reveals under maker-checker, an approved reveal shows the data to the user who asked, not to the approver. */
public class ClientRevealMakerCheckerIntegrationTest extends FeignIntegrationTest {

    private static final String MAKER_CHECKER = "maker-checker";
    private static final String REVEAL = "REVEAL_CLIENTPII";
    private static final String PASSWORD = "A1b2c3d4e5f$";

    private Boolean makerCheckerBefore;

    @Headers({ "Content-Type: application/json", "Accept: application/json" })
    interface RevealApi {

        @RequestLine("POST /v1/privacy/clients/{clientId}?command=reveal")
        Map<String, Object> reveal(@Param("clientId") Long clientId, String body);

        @RequestLine("GET /v1/privacy/clients/{clientId}")
        Map<String, Object> status(@Param("clientId") Long clientId);
    }

    @BeforeAll
    void putRevealsUnderMakerChecker() {
        makerCheckerBefore = ok(() -> fineractClient().globalConfiguration().retrieveOneByName(MAKER_CHECKER)).getEnabled();
        makerChecker(true, true);
    }

    @AfterAll
    void restore() {
        makerChecker(makerCheckerBefore, false);
    }

    private void makerChecker(final Boolean enabled, final boolean forReveals) {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(MAKER_CHECKER,
                new PutGlobalConfigurationsRequest().enabled(enabled)));
        ok(() -> fineractClient().permissions().updatePermissions(new PutPermissionsRequest().putPermissionsItem(REVEAL, forReveals)));
    }

    @Test
    void anApprovedRevealIsForTheUserWhoAsked() {
        final Long clientId = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient()).getClientId();
        final FineractFeignClient maker = userWith("READ_CLIENT", REVEAL);
        final FineractFeignClient checker = userWith("READ_CLIENT", REVEAL + "_CHECKER");

        maker.create(RevealApi.class).reveal(clientId, "{\"reason\":\"Customer at the desk\"}");
        assertThat(sees(maker, clientId)).isFalse();

        final List<AuditData> pending = ok(() -> fineractClient().makerCheckerOr4EyeFunctionality()
                .retrieveCommandsUniversal(Map.of("actionName", "REVEAL", "entityName", "CLIENTPII", "clientId", clientId.toString())));
        assertThat(pending).hasSize(1);
        ok(() -> checker.makerCheckerOr4EyeFunctionality().approveMakerCheckerEntry(pending.getFirst().getId(), "approve"));

        assertThat(sees(maker, clientId)).isTrue();
        assertThat(sees(checker, clientId)).isFalse();
    }

    private static boolean sees(final FineractFeignClient user, final Long clientId) {
        return Boolean.TRUE.equals(user.create(RevealApi.class).status(clientId).get("piiVisible"));
    }

    private FineractFeignClient userWith(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("REVEAL_", 8)).description("Reveal test")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest granted = new PutRolesRoleIdPermissionsRequest();
        for (final String permission : permissions) {
            granted.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, granted));
        final String username = Utils.uniqueRandomStringGenerator("reveal_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Reveal")
                        .lastname("Tester").email(username + "@test.example.org").officeId(1L).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }
}
