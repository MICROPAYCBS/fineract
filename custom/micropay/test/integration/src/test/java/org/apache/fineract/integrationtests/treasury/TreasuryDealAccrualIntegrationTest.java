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

import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryDealsApi;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTreasuryCounterpartiesRequest;
import org.apache.fineract.client.models.PostTreasuryDealTypesRequest;
import org.apache.fineract.client.models.PostTreasuryDealsDealIdRequest;
import org.apache.fineract.client.models.PostTreasuryDealsRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.TreasuryAccountRequest;
import org.apache.fineract.client.models.TreasuryDealCashflow;
import org.apache.fineract.client.models.TreasuryDealData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignJournalEntryHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Treasury accrual and maturity (P2.2): a 30-day placement accrues daily through the "Treasury Accrual" job, a rerun
 * posts nothing, and on maturity the principal and interest come back and the deal is MATURED.
 */
public class TreasuryDealAccrualIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final long HEAD_OFFICE = 1L;
    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final LocalDate VALUE = LocalDate.of(2026, 3, 1);
    private static final String BUSINESS_DATE = "BUSINESS_DATE";

    private FeignAccountHelper glAccounts;
    private FeignJournalEntryHelper journalEntries;
    private FeignBusinessDateHelper businessDates;

    @BeforeEach
    void setup() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
        this.glAccounts = new FeignAccountHelper(fineractClient());
        this.journalEntries = new FeignJournalEntryHelper(fineractClient());
        this.businessDates = new FeignBusinessDateHelper(fineractClient());
    }

    @Test
    void placementAccruesAndMatures() {
        this.businessDates.runAt("01 March 2026", "dd MMMM yyyy", () -> {
            final long bankGl = this.glAccounts.createAssetAccount("TRS_ACC_BANK").getAccountID();
            final long fundGl = this.glAccounts.createAssetAccount("TRS_ACC_FUND").getAccountID();
            final long placedGl = this.glAccounts.createAssetAccount("TRS_ACC_PLACED").getAccountID();
            final long receivableGl = this.glAccounts.createAssetAccount("TRS_ACC_RECV").getAccountID();
            final long incomeGl = this.glAccounts.createIncomeAccount("TRS_ACC_INCOME").getAccountID();
            final long account = ok(() -> accounts().createAccount(new TreasuryAccountRequest().code(code("TRS_"))
                    .name("Accrual settlement").accountType("BANK").glAccountId(bankGl).officeId(HEAD_OFFICE).currencyCode(CURRENCY)))
                    .getResourceId();
            postJournalEntry(bankGl, fundGl, "1000000");
            final long counterparty = ok(() -> deals().createCounterparty(
                    new PostTreasuryCounterpartiesRequest().name("Accrual bank").shortCode(code("CP")).counterpartyType("BANK")))
                    .getResourceId();
            final long type = ok(() -> deals().createDealType(new PostTreasuryDealTypesRequest().code(code("MM")).name("Placement")
                    .instrumentKind("MONEY_MARKET_PLACEMENT").principalGlAccountId(placedGl).interestReceivableGlAccountId(receivableGl)
                    .interestIncomeGlAccountId(incomeGl))).getResourceId();
            final long deal = ok(() -> deals().captureDeal(new PostTreasuryDealsRequest().dealTypeId(type).counterpartyId(counterparty)
                    .settlementAccountId(account).tradeDate("2026-03-01").valueDate("2026-03-01").maturityDate("2026-03-31")
                    .amount(new BigDecimal("500000")).rate(new BigDecimal("12")))).getResourceId();
            final FineractFeignClient approver = userWith("APPROVE_TREASURYDEAL");
            ok(() -> approver.create(TreasuryDealsApi.class).actOnDeal(deal, "approve", new PostTreasuryDealsDealIdRequest()));
            final FineractFeignClient confirmer = userWith("CONFIRM_TREASURYDEAL");
            ok(() -> confirmer.create(TreasuryDealsApi.class).actOnDeal(deal, "confirm",
                    new PostTreasuryDealsDealIdRequest().confirmationReference("C1")));
            final FineractFeignClient settler = userWith("SETTLE_TREASURYDEAL");
            ok(() -> settler.create(TreasuryDealsApi.class).actOnDeal(deal, "settle", new PostTreasuryDealsDealIdRequest()));

            // day 16: the job closes the 15th, accruing the 15 days 1-15 March: 500,000 x 0.12 x 15/365 = 2,465.75
            this.businessDates.updateBusinessDate(BUSINESS_DATE, VALUE.plusDays(15).toString());
            SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_ACCR");
            TreasuryDealData view = ok(() -> deals().retrieveDeal(deal));
            assertThat(view.getLifecycle().getAccruedToDate()).isEqualTo(LocalDate.of(2026, 3, 16));
            assertThat(view.getLifecycle().getInterestAccrued()).isEqualByComparingTo("2465.75");
            final int accruals = view.getAccruals().size();
            SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_ACCR");
            assertThat(ok(() -> deals().retrieveDeal(deal)).getAccruals()).hasSize(accruals);

            // after maturity: 4,931.51 interest and the principal back, deal MATURED
            this.businessDates.updateBusinessDate(BUSINESS_DATE, LocalDate.of(2026, 4, 1).toString());
            SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_ACCR");
            view = ok(() -> deals().retrieveDeal(deal));
            assertThat(view.getStatus()).isEqualTo("MATURED");
            assertThat(view.getLifecycle().getInterestAccrued()).isEqualByComparingTo("4931.51");
            Assertions.assertThat(view.getCashflows().stream().map(TreasuryDealCashflow::getStatus).toList()).containsOnly("SETTLED");
            assertThat(ok(() -> accounts().retrievePosition(account)).getBalance()).isEqualByComparingTo("1004931.51");
            assertThat(ok(() -> deals().retrieveExposure(counterparty)).getExposure()).isEqualByComparingTo("0");
        });
    }

    private TreasuryDealsApi deals() {
        return fineractClient().create(TreasuryDealsApi.class);
    }

    private TreasuryAccountsApi accounts() {
        return fineractClient().create(TreasuryAccountsApi.class);
    }

    private FineractFeignClient userWith(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TRS_ROLE_", 8)).description("Treasury test")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest grant = new PutRolesRoleIdPermissionsRequest();
        grant.putPermissionsItem("READ_TREASURYDEAL", true);
        for (final String permission : permissions) {
            grant.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, grant));
        final String username = Utils.uniqueRandomStringGenerator("trs_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Treasury")
                        .lastname("Tester").email(username + "@test.example.org").officeId(HEAD_OFFICE).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }

    private void postJournalEntry(final long debitGl, final long creditGl, final String amount) {
        final BigDecimal value = new BigDecimal(amount);
        this.journalEntries.createJournalEntry(
                new JournalEntryCommand().amount(value).officeId(HEAD_OFFICE).currencyCode(CURRENCY).locale("en").dateFormat("uuuu-MM-dd")
                        .transactionDate(VALUE).addDebitsItem(new SingleDebitOrCreditEntryCommand().glAccountId(debitGl).amount(value))
                        .addCreditsItem(new SingleDebitOrCreditEntryCommand().glAccountId(creditGl).amount(value)));
    }

    private static String code(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }
}
