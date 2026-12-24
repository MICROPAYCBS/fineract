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

import feign.Response;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostOfficesRequest;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class ReportBranchAccessIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final long HEAD_OFFICE = 1L;

    @ParameterizedTest
    @ValueSource(strings = { "GeneralLedgerReport Table", "Trial Balance Table", "Balance Sheet Table", "Income Statement Table" })
    void aBranchUserRunsAccountingReportsOnlyForTheOwnOffices(final String report) {
        final Long branch = newOffice(HEAD_OFFICE);
        final Long subBranch = newOffice(branch);
        final Long otherBranch = newOffice(HEAD_OFFICE);
        final FineractFeignClient branchUser = createReader(branch);

        Assertions.assertThat(status(branchUser, report, branch, false)).isEqualTo(200);
        Assertions.assertThat(status(branchUser, report, subBranch, false)).isEqualTo(200);
        Assertions.assertThat(status(branchUser, report, null, false)).isEqualTo(200);
        Assertions.assertThat(status(branchUser, report, otherBranch, false)).isEqualTo(403);
        Assertions.assertThat(status(branchUser, report, HEAD_OFFICE, false)).isEqualTo(403);
        Assertions.assertThat(status(branchUser, report, -1L, false)).isEqualTo(403);

        Assertions.assertThat(status(fineractClient(), report, otherBranch, false)).isEqualTo(200);
        Assertions.assertThat(status(fineractClient(), report, HEAD_OFFICE, false)).isEqualTo(200);
    }

    @Test
    void theCsvExportFollowsTheSameRule() {
        final Long branch = newOffice(HEAD_OFFICE);
        final Long otherBranch = newOffice(HEAD_OFFICE);
        final FineractFeignClient branchUser = createReader(branch);

        Assertions.assertThat(status(branchUser, "Trial Balance Table", branch, true)).isEqualTo(200);
        Assertions.assertThat(status(branchUser, "Trial Balance Table", otherBranch, true)).isEqualTo(403);
    }

    @Test
    void theLoanOfficerListFollowsTheSameRule() {
        final Long branch = newOffice(HEAD_OFFICE);
        final Long otherBranch = newOffice(HEAD_OFFICE);
        final FineractFeignClient branchUser = createReader(branch);

        Assertions.assertThat(run(branchUser, "loanOfficerIdSelectAll", Map.of("parameterType", "true", "R_officeId", branch.toString())))
                .isEqualTo(200);
        Assertions
                .assertThat(
                        run(branchUser, "loanOfficerIdSelectAll", Map.of("parameterType", "true", "R_officeId", otherBranch.toString())))
                .isEqualTo(403);
        Assertions.assertThat(run(branchUser, "OfficeIdSelectOne", Map.of("parameterType", "true"))).isEqualTo(200);
    }

    private int status(final FineractFeignClient client, final String report, final Long officeId, final boolean csv) {
        final Map<String, String> params = new HashMap<>(Map.of("R_endDate", "2024-02-29", "R_currencyId", "USD"));
        // A parameter that the report does not declare is refused with a 403 of its own.
        if (!report.startsWith("Balance Sheet")) {
            params.put("R_startDate", "2024-02-01");
            params.put("R_departmentId", "-1");
        }
        if (report.startsWith("GeneralLedger")) {
            params.put("R_GLAccountNO", "1");
        }
        if (officeId != null) {
            params.put("R_officeId", officeId.toString());
        }
        if (csv) {
            params.put("exportCSV", "true");
        }
        return run(client, report, params);
    }

    private int run(final FineractFeignClient client, final String report, final Map<String, String> params) {
        try (Response response = client.runReports().runReportGetFile(report, params)) {
            return response.status();
        }
    }

    private Long newOffice(final Long parentId) {
        return ok(() -> fineractClient().offices()
                .createOffice(new PostOfficesRequest().parentId(parentId).name(Utils.uniqueRandomStringGenerator("O_", 9))
                        .openingDate(LocalDate.of(2007, 7, 1)).dateFormat("yyyy-MM-dd").locale("en")))
                .getOfficeId();
    }

    private FineractFeignClient createReader(final Long officeId) {
        final Long roleId = ok(() -> fineractClient().roles().createRole(
                new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TEST_ROLE_", 10)).description("Report test role")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(roleId,
                new PutRolesRoleIdPermissionsRequest().putPermissionsItem("REPORTING_SUPER_USER", true)));
        final String username = Utils.uniqueRandomStringGenerator("reports_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Report")
                        .lastname("Reader").email(username + "@test.example.org").officeId(officeId).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }
}
