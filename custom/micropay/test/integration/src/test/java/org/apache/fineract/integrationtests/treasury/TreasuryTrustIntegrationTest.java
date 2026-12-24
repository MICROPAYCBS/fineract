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
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryDealsApi;
import org.apache.fineract.client.feign.services.TreasuryEMoneyTrustApi;
import org.apache.fineract.client.feign.services.TreasuryLimitsApi;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.InterestRow;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTreasuryCounterpartiesRequest;
import org.apache.fineract.client.models.PostTreasuryDealTypesRequest;
import org.apache.fineract.client.models.PostTreasuryDealsDealIdRequest;
import org.apache.fineract.client.models.PostTreasuryDealsRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.Statement;
import org.apache.fineract.client.models.TreasuryAccountRequest;
import org.apache.fineract.client.models.TreasuryBreachData;
import org.apache.fineract.client.models.TreasuryTrustAsset;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The e-money trust against the real GL: a shortfall raises a breach at once, a rerun replaces the date until another
 * user submits it, and the nightly jobs record a trust deal's interest on the day it was earned.
 */
public class TreasuryTrustIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final String PASSWORD = "A1b2c3d4e5f$";

    /** The endpoints whose bodies the generated client leaves out. */
    interface TrustCommands {

        @RequestLine("PUT /v1/treasury/settings/tenant")
        @Headers("Content-Type: application/json")
        CommandProcessingResult updateSetting(Map<String, Object> body);

        @RequestLine("PUT /v1/treasury/trust/accounts/{id}")
        @Headers("Content-Type: application/json")
        CommandProcessingResult updateAccount(@Param("id") Long id, Map<String, Object> body);

        @RequestLine("POST /v1/treasury/trust/holdings")
        @Headers("Content-Type: application/json")
        CommandProcessingResult hold(Map<String, Object> body);

        @RequestLine("POST /v1/treasury/trust/emoney-balances")
        @Headers("Content-Type: application/json")
        CommandProcessingResult importEMoney(Map<String, Object> body);

        @RequestLine("POST /v1/treasury/trust/reconciliations")
        @Headers("Content-Type: application/json")
        CommandProcessingResult reconcile(Map<String, Object> body);

        @RequestLine("POST /v1/treasury/trust/reconciliations/{id}?command=submit")
        @Headers("Content-Type: application/json")
        CommandProcessingResult submit(@Param("id") Long id, Map<String, Object> body);

        @RequestLine("POST /v1/treasury/limits")
        @Headers("Content-Type: application/json")
        CommandProcessingResult createLimit(Map<String, Object> body);

        @RequestLine("POST /v1/treasury/limits/{id}?command={command}")
        @Headers("Content-Type: application/json")
        CommandProcessingResult actOnLimit(@Param("id") Long id, @Param("command") String command, Map<String, Object> body);
    }

    private FeignAccountHelper glAccounts;
    private Long office;

    @BeforeEach
    void setup() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
        this.glAccounts = new FeignAccountHelper(fineractClient());
        this.office = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
    }

    @Test
    void aShortfallRaisesABreachAndASubmittedDateIsLocked() {
        final LocalDate date = unreconciledDate();
        final Long gl = this.glAccounts.createAssetAccount("TRS_TRUST").getAccountID().longValue();
        final Long account = trustAccount(gl);
        final Long bank = counterparty();
        ok(() -> commands().updateAccount(account, Map.of("bankCounterpartyId", bank, "trusteeName", "IT trustees")));
        deposit(gl, date, "900");
        final Long limit = ok(
                () -> commands().createLimit(Map.of("code", code("IT_SHORTFALL_"), "name", "IT shortfall", "metric", "TRUST_SHORTFALL",
                        "scopeType", "INSTITUTION", "currencyCode", CURRENCY, "comparison", "MAX", "hardLevel", 0, "unit", "AMOUNT")))
                .getResourceId();
        ok(() -> commands().actOnLimit(limit, "activate", Map.of()));
        ok(() -> commands().updateSetting(Map.of("emoneySource", "IMPORTED")));
        try {
            assertThat(fail(() -> reconcile(date)).getStatus()).as("no e-money imported for the date").isEqualTo(403);
            importEMoney(date, BigDecimal.ONE);
            final Long first = reconcile(date);
            final Statement covered = ok(() -> trust().statement(first, (String) null));
            assertThat(covered.getShortfall()).isEqualByComparingTo("0");
            final TreasuryTrustAsset asset = covered.getAssets().stream().filter(a -> account.equals(a.getTrustAccountId())).findFirst()
                    .orElseThrow();
            assertThat(asset.getAmount()).isEqualByComparingTo("900");
            assertThat(asset.getInstitutionId()).isEqualTo(bank);
            Assertions.assertThat(breaches(limit)).isEmpty();

            // other trust accounts may hold dollars too, so the e-money is set 100 above all that is eligible
            importEMoney(date, covered.getEligibleTotal().add(new BigDecimal("100")));
            final Long second = reconcile(date);
            assertThat(ok(() -> trust().statement(second, (String) null)).getShortfall()).isEqualByComparingTo("100");
            assertThat(fail(() -> trust().statement(first, (String) null)).getStatus()).as("replaced").isEqualTo(403);
            final List<TreasuryBreachData> breaches = breaches(limit);
            Assertions.assertThat(breaches).hasSize(1);
            assertThat(breaches.getFirst().getLevel()).isEqualTo("HARD");
            assertThat(breaches.getFirst().getObservedValue()).isEqualByComparingTo("100");
            assertThat(ok(() -> trust().breakdown(date.toString(), CURRENCY)).getRunId()).isEqualTo(second);

            assertThat(fail(() -> commands().submit(second, Map.of())).getStatus()).as("by who made it").isEqualTo(403);
            final TrustCommands other = userWith("SUBMIT_TREASURYTRUSTRECON").create(TrustCommands.class);
            ok(() -> other.submit(second, Map.of()));
            assertThat(fail(() -> reconcile(date)).getStatus()).as("locked").isEqualTo(403);
        } finally {
            ok(() -> commands().updateSetting(Map.of("emoneySource", "FINERACT_SAVINGS")));
            ok(() -> commands().actOnLimit(limit, "deactivate", Map.of()));
        }
    }

    @Test
    void theNightlyJobsRecordATrustDealsInterestOnTheDayItWasEarned() {
        final FeignBusinessDateHelper businessDates = new FeignBusinessDateHelper(fineractClient());
        businessDates.runAt("01 March 2026", "dd MMMM yyyy", () -> {
            final Long account = trustAccount(this.glAccounts.createAssetAccount("TRS_TRUST").getAccountID().longValue());
            final Long deal = settledPlacement();
            ok(() -> commands().hold(Map.of("dealId", deal, "trustAccountId", account)));
            try {
                // the night of the 16th closes the 15th: 500,000 x 12% x 15/365 = 2,465.75, earned by the 15th
                businessDates.updateBusinessDate("BUSINESS_DATE", "2026-03-16");
                nightlyJobs();
                assertThat(interest(deal, "2026-03-15")).isEqualByComparingTo("2465.75");
                businessDates.updateBusinessDate("BUSINESS_DATE", "2026-03-17");
                nightlyJobs();
                assertThat(interest(deal, "2026-03-16")).isEqualByComparingTo("164.39");
                nightlyJobs();
                assertThat(interest(deal, "2026-03-16")).as("a rerun records the same").isEqualByComparingTo("164.39");
            } finally {
                ok(() -> trust().deleteHolding(deal));
            }
        });
    }

    private static void nightlyJobs() {
        SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_ACCR");
        SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_TRST");
    }

    private BigDecimal interest(final Long deal, final String date) {
        return ok(() -> trust().interest(date, date, CURRENCY)).getRows().stream().filter(r -> deal.equals(r.getDealId()))
                .map(InterestRow::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** A past date of its own for each run of the test, since a submitted date stays locked. */
    private LocalDate unreconciledDate() {
        LocalDate date;
        do {
            date = LocalDate.of(2012, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(4000));
        } while (!reconciledOn(date).isEmpty());
        return date;
    }

    private List<?> reconciledOn(final LocalDate date) {
        return ok(() -> trust().reconciliations(date.toString(), date.toString(), CURRENCY));
    }

    private Long trustAccount(final Long gl) {
        return ok(() -> fineractClient().create(TreasuryAccountsApi.class).createAccount(new TreasuryAccountRequest().code(code("TRS_"))
                .name("IT trust").accountType("TRUST").glAccountId(gl).officeId(this.office).currencyCode(CURRENCY))).getResourceId();
    }

    private Long counterparty() {
        return ok(() -> deals().createCounterparty(
                new PostTreasuryCounterpartiesRequest().name("Trust bank").shortCode(code("CP")).counterpartyType("BANK"))).getResourceId();
    }

    private Long settledPlacement() {
        final Long bankGl = this.glAccounts.createAssetAccount("TRS_TR_BANK").getAccountID().longValue();
        final Long placedGl = this.glAccounts.createAssetAccount("TRS_TR_PLACED").getAccountID().longValue();
        final Long receivableGl = this.glAccounts.createAssetAccount("TRS_TR_RECV").getAccountID().longValue();
        final Long incomeGl = this.glAccounts.createIncomeAccount("TRS_TR_INCOME").getAccountID().longValue();
        final Long settlement = ok(
                () -> fineractClient().create(TreasuryAccountsApi.class).createAccount(new TreasuryAccountRequest().code(code("TRS_"))
                        .name("IT settlement").accountType("BANK").glAccountId(bankGl).officeId(this.office).currencyCode(CURRENCY)))
                .getResourceId();
        deposit(bankGl, LocalDate.of(2026, 3, 1), "1000000");
        final Long counterparty = counterparty();
        final Long type = ok(() -> deals().createDealType(
                new PostTreasuryDealTypesRequest().code(code("MM")).name("Placement").instrumentKind("MONEY_MARKET_PLACEMENT")
                        .principalGlAccountId(placedGl).interestReceivableGlAccountId(receivableGl).interestIncomeGlAccountId(incomeGl)))
                .getResourceId();
        final Long deal = ok(() -> deals().captureDeal(new PostTreasuryDealsRequest().dealTypeId(type).counterpartyId(counterparty)
                .settlementAccountId(settlement).tradeDate("2026-03-01").valueDate("2026-03-01").maturityDate("2026-03-31")
                .amount(new BigDecimal("500000")).rate(new BigDecimal("12")))).getResourceId();
        final TreasuryDealsApi approver = userWith("APPROVE_TREASURYDEAL").create(TreasuryDealsApi.class);
        ok(() -> approver.actOnDeal(deal, "approve", new PostTreasuryDealsDealIdRequest()));
        final TreasuryDealsApi confirmer = userWith("CONFIRM_TREASURYDEAL").create(TreasuryDealsApi.class);
        ok(() -> confirmer.actOnDeal(deal, "confirm", new PostTreasuryDealsDealIdRequest().confirmationReference("C1")));
        final TreasuryDealsApi settler = userWith("SETTLE_TREASURYDEAL").create(TreasuryDealsApi.class);
        ok(() -> settler.actOnDeal(deal, "settle", new PostTreasuryDealsDealIdRequest()));
        return deal;
    }

    private void deposit(final Long gl, final LocalDate date, final String amount) {
        final Long funding = this.glAccounts.createIncomeAccount("TRS_TR_FUND").getAccountID().longValue();
        final BigDecimal value = new BigDecimal(amount);
        ok(() -> fineractClient().journalEntries().createGLJournalEntry("",
                new JournalEntryCommand().officeId(this.office).currencyCode(CURRENCY).locale("en").dateFormat("uuuu-MM-dd")
                        .transactionDate(date).debits(List.of(new SingleDebitOrCreditEntryCommand().glAccountId(gl).amount(value)))
                        .credits(List.of(new SingleDebitOrCreditEntryCommand().glAccountId(funding).amount(value)))));
    }

    private void importEMoney(final LocalDate date, final BigDecimal customers) {
        ok(() -> commands().importEMoney(Map.of("balanceDate", date.toString(), "currencyCode", CURRENCY, "customers", customers)));
    }

    private Long reconcile(final LocalDate date) {
        return commands().reconcile(Map.of("asOfDate", date.toString(), "currencyCode", CURRENCY)).getResourceId();
    }

    private List<TreasuryBreachData> breaches(final Long limit) {
        return ok(() -> fineractClient().create(TreasuryLimitsApi.class).retrieveBreaches(Map.<String, Object>of("limitId", limit)));
    }

    private TreasuryEMoneyTrustApi trust() {
        return fineractClient().create(TreasuryEMoneyTrustApi.class);
    }

    private TreasuryDealsApi deals() {
        return fineractClient().create(TreasuryDealsApi.class);
    }

    private TrustCommands commands() {
        return fineractClient().create(TrustCommands.class);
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

    private static String code(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }
}
