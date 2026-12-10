/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.treasury;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryLiquidityApi;
import org.apache.fineract.client.feign.services.TreasuryLiquidityApi.CreateRunQueryParams;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTreasuryAssumptionsIdRequest;
import org.apache.fineract.client.models.PostTreasuryAssumptionsRequest;
import org.apache.fineract.client.models.PostTreasuryAssumptionsRequestAssumption;
import org.apache.fineract.client.models.PostTreasuryLadderItemsRequest;
import org.apache.fineract.client.models.PostTreasuryRunsRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.PutTreasuryAssumptionsIdRequest;
import org.apache.fineract.client.models.TreasuryRunData;
import org.apache.fineract.client.models.TreasuryRunLine;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Treasury liquidity ladder (P3.1): an assumption set is activated by another user, a ladder item is configured, and a
 * ladder run stores lines whose opening stock matches the treasury account positions; a rerun replaces it.
 */
public class TreasuryLiquidityIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final String PASSWORD = "A1b2c3d4e5f$";

    @BeforeEach
    void setup() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
    }

    @Test
    void ladderRunWithAnActivatedAssumptionSetAndALadderItem() {
        final String code = Utils.uniqueRandomStringGenerator("IT_", 8);
        final Long setId = ok(() -> liquidity().createAssumptionSet(new PostTreasuryAssumptionsRequest().code(code).name("IT assumptions")
                .effectiveDate("2020-01-01")
                .assumptions(List.of(
                        new PostTreasuryAssumptionsRequestAssumption().type("CORE_SHARE").source("SAVINGS").rate(new BigDecimal("70")),
                        new PostTreasuryAssumptionsRequestAssumption().type("RUN_OFF").source("SAVINGS").bucketCode("ON")
                                .rate(new BigDecimal("10"))))))
                .getResourceId();
        final FineractFeignClient checker = userWith("READ_TREASURYASSUMPTIONSET", "ACTIVATE_TREASURYASSUMPTIONSET");
        ok(() -> checker.create(TreasuryLiquidityApi.class).actOnAssumptionSet(setId, "activate", new PostTreasuryAssumptionsIdRequest()));
        assertThat(ok(() -> liquidity().retrieveAssumptionSet(setId)).getStatus()).isEqualTo("ACTIVE");
        assertThat(fail(() -> liquidity().updateAssumptionSet(setId, new PutTreasuryAssumptionsIdRequest().name("Changed"))).getStatus())
                .isEqualTo(403);

        ok(() -> liquidity().createLadderItem(new PostTreasuryLadderItemsRequest().name("IT salaries").direction("OUTFLOW")
                .amount(new BigDecimal("12345")).currencyCode(CURRENCY).dayOfMonth(25).activeFrom("2020-01-01")));

        final Long runId = ok(() -> liquidity().createRun(new PostTreasuryRunsRequest(),
                new CreateRunQueryParams().type("ladder").currency(CURRENCY).assumptionSetId(setId))).getResourceId();
        final TreasuryRunData view = ok(() -> liquidity().retrieveRun(runId));
        assertThat(view.getAssumptionSetId()).isEqualTo(setId);
        assertThat(view.getBuckets()).isNotEmpty();
        final List<TreasuryRunLine> lines = ok(() -> liquidity().retrieveRunLines(runId));
        Assertions.assertThat(lines).anyMatch(l -> "FIXED".equals(l.getSource()) && "IT salaries".equals(l.getProductName()));
        final BigDecimal opening = lines.stream().filter(l -> "OPENING".equals(l.getSource())).map(TreasuryRunLine::getContractual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(view.getOpening()).isEqualByComparingTo(opening);

        ok(() -> liquidity().createRun(new PostTreasuryRunsRequest(),
                new CreateRunQueryParams().type("ladder").currency(CURRENCY).assumptionSetId(setId)));
        assertThat(fail(() -> liquidity().retrieveRun(runId)).getStatus()).isEqualTo(403);
    }

    private TreasuryLiquidityApi liquidity() {
        return fineractClient().create(TreasuryLiquidityApi.class);
    }

    private FineractFeignClient userWith(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TRS_ROLE_", 8)).description("Treasury test")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest grant = new PutRolesRoleIdPermissionsRequest();
        for (final String permission : permissions) {
            grant.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, grant));
        final String username = Utils.uniqueRandomStringGenerator("trs_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Treasury")
                        .lastname("Tester").email(username + "@test.example.org").officeId(1L).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }
}
