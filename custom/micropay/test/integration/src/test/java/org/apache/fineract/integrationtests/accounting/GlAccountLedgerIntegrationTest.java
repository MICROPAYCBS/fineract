/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.accounting;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.AdvancedGlAccountEnquiryApi;
import org.apache.fineract.client.feign.services.GlAccountLedgerApi;
import org.apache.fineract.client.models.GetGlAccountEnquiryResponse;
import org.apache.fineract.client.models.GetGlAccountLedgerResponse;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.ResultsetColumnHeaderData;
import org.apache.fineract.client.models.ResultsetRowData;
import org.apache.fineract.client.models.RunReportsResponse;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

public class GlAccountLedgerIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";

    @Test
    void theLedgerShowsDebitsAsDebitsAndClosesOnTheEnquiryBalance() {
        final Long office = newOffice();
        final Long asset = newAsset();
        final Long liability = newLiability();
        post(office, LocalDate.of(2024, 1, 10), asset, liability, 100);
        post(office, LocalDate.of(2024, 2, 10), asset, liability, 40);
        post(office, LocalDate.of(2024, 2, 11), liability, asset, 15);

        final GetGlAccountLedgerResponse assetLedger = february(office, asset);
        assertSummary(assetLedger, 100, 40, 15, 125);
        assertThat(assetLedger.getEntries()).hasSize(2);
        assertThat(assetLedger.getEntries().getFirst().getCredit()).isEqualByComparingTo("15");
        assertThat(assetLedger.getEntries().getLast().getDebit()).isEqualByComparingTo("40");
        assertThat(assetLedger.getEntries().getLast().getRunningBalance()).isEqualByComparingTo("140");
        assertSummary(february(office, liability), 100, 15, 40, 125);

        // The entries are older than the balance snapshots, which the enquiry starts from, until the nightly update has
        // run.
        SchedulerJobHelper.executeAndAwaitJobByShortName("GLB_SNAP");
        assertSummary(february(office, asset), 100, 40, 15, 125);
        assertSummary(february(office, liability), 100, 15, 40, 125);
        assertThat(enquiryBalance(office, asset)).isEqualByComparingTo("125");
        assertThat(enquiryBalance(office, liability)).isEqualByComparingTo("125");
    }

    @Test
    void theGeneralLedgerReportAgreesWithTheLedger() {
        final Long office = newOffice();
        final Long asset = newAsset();
        final Long liability = newLiability();
        post(office, LocalDate.of(2024, 1, 10), asset, liability, 100);
        post(office, LocalDate.of(2024, 2, 10), asset, liability, 40);
        post(office, LocalDate.of(2024, 2, 11), liability, asset, 15);

        Assertions.assertThat(report(office, asset)).containsExactly("debit 0 credit 15 opening 100 balance 125",
                "debit 40 credit 0 opening 100 balance 140");
        Assertions.assertThat(report(office, liability)).containsExactly("debit 15 credit 0 opening 100 balance 125",
                "debit 0 credit 40 opening 100 balance 140");
    }

    @Test
    void aBranchUserReadsOnlyTheOwnBranch() {
        final Long ownBranch = newOffice();
        final Long otherBranch = newOffice();
        final Long asset = newAsset();
        final Long liability = newLiability();
        final LocalDate today = Utils.getLocalDateOfTenant();
        post(ownBranch, today, asset, liability, 7);
        post(otherBranch, today, asset, liability, 9);
        final FineractFeignClient branchUser = createReader(ownBranch);

        assertThat(fail(() -> branchUser.create(GlAccountLedgerApi.class).retrieveLedger(asset, "2024-02-01", "2024-02-29", otherBranch,
                "USD", null)).getStatus()).isEqualTo(403);
        ok(() -> branchUser.create(GlAccountLedgerApi.class).retrieveLedger(asset, "2024-02-01", "2024-02-29", ownBranch, "USD", null));

        Assertions.assertThat(officesFound(branchUser)).contains(ownBranch).doesNotContain(otherBranch);
        Assertions.assertThat(officesFound(fineractClient())).contains(ownBranch, otherBranch);
    }

    private List<Long> officesFound(final FineractFeignClient client) {
        return ok(
                () -> client.create(AdvancedGlAccountEnquiryApi.class).enquire(null, null, null, null, "USD", null, null, null, null, null))
                .stream().map(GetGlAccountEnquiryResponse::getOfficeId).toList();
    }

    /** One line per report row, newest first. */
    private List<String> report(final Long officeId, final Long accountId) {
        final RunReportsResponse report = ok(() -> fineractClient().runReports().runReportGetDataWithHttpInfo("GeneralLedgerReport Table",
                Map.of("R_startDate", "2024-02-01", "R_endDate", "2024-02-29", "R_officeId", officeId.toString(), "R_GLAccountNO",
                        accountId.toString(), "R_currencyId", "USD", "R_departmentId", "-1")))
                .getData();
        final List<String> columns = report.getColumnHeaders().stream().map(ResultsetColumnHeaderData::getColumnName).toList();
        return report.getData().stream().map(ResultsetRowData::getRow)
                .map(row -> "debit " + amount(row.get(columns.indexOf("debit_amount"))) + " credit "
                        + amount(row.get(columns.indexOf("credit_amount"))) + " opening "
                        + amount(row.get(columns.indexOf("openingbalance"))) + " balance "
                        + amount(row.get(columns.indexOf("cumulative_sum"))))
                .toList();
    }

    private static int amount(final Object value) {
        return new BigDecimal(value.toString()).intValueExact();
    }

    private FineractFeignClient createReader(final Long officeId) {
        final Long roleId = ok(() -> fineractClient().roles().createRole(
                new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TEST_ROLE_", 10)).description("Ledger test role")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(roleId,
                new PutRolesRoleIdPermissionsRequest().putPermissionsItem("READ_GLACCOUNT", true)));
        final String username = Utils.uniqueRandomStringGenerator("reader_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Ledger")
                        .lastname("Reader").email(username + "@test.example.org").officeId(officeId).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }

    private Long newOffice() {
        return new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
    }

    private Long newAsset() {
        return new FeignAccountHelper(fineractClient()).createAssetAccount(Utils.uniqueRandomStringGenerator("LDG_A_", 6)).getAccountID()
                .longValue();
    }

    private Long newLiability() {
        return new FeignAccountHelper(fineractClient()).createLiabilityAccount(Utils.uniqueRandomStringGenerator("LDG_L_", 6))
                .getAccountID().longValue();
    }

    private static void assertSummary(final GetGlAccountLedgerResponse ledger, final int opening, final int debit, final int credit,
            final int closing) {
        assertThat(ledger.getSummary().getOpeningBalance()).isEqualByComparingTo(BigDecimal.valueOf(opening));
        assertThat(ledger.getSummary().getTotalDebit()).isEqualByComparingTo(BigDecimal.valueOf(debit));
        assertThat(ledger.getSummary().getTotalCredit()).isEqualByComparingTo(BigDecimal.valueOf(credit));
        assertThat(ledger.getSummary().getClosingBalance()).isEqualByComparingTo(BigDecimal.valueOf(closing));
    }

    private void post(final Long officeId, final LocalDate date, final Long debit, final Long credit, final int amount) {
        ok(() -> fineractClient().journalEntries().createGLJournalEntry("",
                new JournalEntryCommand().officeId(officeId).currencyCode("USD").locale("en").dateFormat("uuuu-MM-dd").transactionDate(date)
                        .debits(List.of(line(debit, amount))).credits(List.of(line(credit, amount)))));
    }

    private static SingleDebitOrCreditEntryCommand line(final Long accountId, final int amount) {
        return new SingleDebitOrCreditEntryCommand().glAccountId(accountId).amount(BigDecimal.valueOf(amount));
    }

    private GetGlAccountLedgerResponse february(final Long officeId, final Long accountId) {
        return ok(() -> fineractClient().create(GlAccountLedgerApi.class).retrieveLedger(accountId, "2024-02-01", "2024-02-29", officeId,
                "USD", null));
    }

    private BigDecimal enquiryBalance(final Long officeId, final Long accountId) {
        return ok(() -> fineractClient().create(AdvancedGlAccountEnquiryApi.class).enquire(null, null, officeId, null, "USD", null, null,
                null, "2024-02-29", null)).stream().filter(row -> accountId.equals(row.getGlAccountId()))
                .map(GetGlAccountEnquiryResponse::getBalance).findFirst().orElseThrow();
    }
}
