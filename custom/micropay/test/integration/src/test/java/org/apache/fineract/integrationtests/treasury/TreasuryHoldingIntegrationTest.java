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
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryDealsApi;
import org.apache.fineract.client.feign.services.TreasuryHoldingsApi;
import org.apache.fineract.client.feign.services.TreasuryHoldingsApi.RetrievePortfolioQueryParams;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.Event;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTreasuryCounterpartiesRequest;
import org.apache.fineract.client.models.PostTreasuryDealTypesRequest;
import org.apache.fineract.client.models.PostTreasuryDealsDealIdRequest;
import org.apache.fineract.client.models.PostTreasuryDealsRequest;
import org.apache.fineract.client.models.PostTreasuryPricesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.PutTreasuryEclParametersRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.TreasuryAccountRequest;
import org.apache.fineract.client.models.TreasuryDealData;
import org.apache.fineract.client.models.TreasuryDealHolding;
import org.apache.fineract.client.models.TreasuryPortfolioData;
import org.apache.fineract.client.models.TreasuryPortfolioHolding;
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
 * Treasury holdings (P2.3): a bond at FVOCI is revalued by the "Treasury Valuation" job, gets an expected credit loss,
 * is pledged (and cannot be sold while pledged), then sold: its fair value adjustment and loss allowance leave with it.
 */
public class TreasuryHoldingIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final long HEAD_OFFICE = 1L;
    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final LocalDate VALUE = LocalDate.of(2026, 3, 2);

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
    void bondAtFvociIsRevaluedImpairedPledgedAndSold() {
        this.businessDates.runAt("02 March 2026", "dd MMMM yyyy", () -> {
            final long bankGl = this.glAccounts.createAssetAccount("TRS_HLD_BANK").getAccountID();
            final long fundGl = this.glAccounts.createAssetAccount("TRS_HLD_FUND").getAccountID();
            final String isin = Utils.uniqueRandomStringGenerator("UG", 9).toUpperCase() + "7";
            final PostTreasuryDealTypesRequest dealType = new PostTreasuryDealTypesRequest()
                    .principalGlAccountId(glId(this.glAccounts.createAssetAccount("TRS_HLD_BOND").getAccountID()))
                    .interestReceivableGlAccountId(glId(this.glAccounts.createAssetAccount("TRS_HLD_RECV").getAccountID()))
                    .interestIncomeGlAccountId(glId(this.glAccounts.createIncomeAccount("TRS_HLD_INC").getAccountID()))
                    .premiumGlAccountId(glId(this.glAccounts.createAssetAccount("TRS_HLD_PREM").getAccountID()))
                    .discountGlAccountId(glId(this.glAccounts.createAssetAccount("TRS_HLD_DISC").getAccountID()))
                    .realisedGainGlAccountId(glId(this.glAccounts.createIncomeAccount("TRS_HLD_GAIN").getAccountID()))
                    .realisedLossGlAccountId(glId(this.glAccounts.createExpenseAccount("TRS_HLD_LOSS").getAccountID()))
                    .fairValueAdjustmentGlAccountId(glId(this.glAccounts.createAssetAccount("TRS_HLD_FVA").getAccountID()))
                    .fairValueReserveGlAccountId(glId(this.glAccounts.createEquityAccount("TRS_HLD_OCI").getAccountID()))
                    .impairmentExpenseGlAccountId(glId(this.glAccounts.createExpenseAccount("TRS_HLD_IMP").getAccountID()));
            final long account = ok(() -> accounts().createAccount(new TreasuryAccountRequest().code(code("TRS_"))
                    .name("Holding settlement").accountType("BANK").glAccountId(bankGl).officeId(HEAD_OFFICE).currencyCode(CURRENCY)))
                    .getResourceId();
            postJournalEntry(bankGl, fundGl, "200000000");
            final long counterparty = ok(() -> deals().createCounterparty(new PostTreasuryCounterpartiesRequest().name("Government")
                    .shortCode(code("GV")).counterpartyType("GOVERNMENT").rating(code("R")))).getResourceId();
            final long pledgee = ok(() -> deals().createCounterparty(
                    new PostTreasuryCounterpartiesRequest().name("Central bank").shortCode(code("CB")).counterpartyType("CENTRAL_BANK")))
                    .getResourceId();
            final long type = ok(() -> deals().createDealType(
                    dealType.code(code("BD")).name("Bond at FVOCI").instrumentKind("GOVERNMENT_BOND").defaultDayCount("ACT_ACT")))
                    .getResourceId();
            final long deal = ok(() -> deals()
                    .captureDeal(new PostTreasuryDealsRequest().dealTypeId(type).counterpartyId(counterparty).settlementAccountId(account)
                            .tradeDate("2026-03-02").valueDate("2026-03-02").maturityDate("2031-03-15").amount(new BigDecimal("100000000"))
                            .rate(new BigDecimal("14")).cleanPrice(new BigDecimal("98.5")).isin(isin).classification("FVOCI")))
                    .getResourceId();
            final FineractFeignClient approver = userWith("APPROVE_TREASURYDEAL");
            ok(() -> approver.create(TreasuryDealsApi.class).actOnDeal(deal, "approve", new PostTreasuryDealsDealIdRequest()));
            final FineractFeignClient confirmer = userWith("CONFIRM_TREASURYDEAL");
            ok(() -> confirmer.create(TreasuryDealsApi.class).actOnDeal(deal, "confirm",
                    new PostTreasuryDealsDealIdRequest().confirmationReference("C")));
            final FineractFeignClient settler = userWith("SETTLE_TREASURYDEAL");
            ok(() -> settler.create(TreasuryDealsApi.class).actOnDeal(deal, "settle", new PostTreasuryDealsDealIdRequest()));

            // the 15th closes at 99.00: the adjustment is fair value less amortised cost, posted to OCI. The business
            // date moves first: a price may not be dated after it.
            this.businessDates.updateBusinessDate("BUSINESS_DATE", LocalDate.of(2026, 3, 16).toString());
            ok(() -> holdings().createPrices(new PostTreasuryPricesRequest().instrumentId(isin).priceDate("2026-03-13")
                    .cleanPrice(new BigDecimal("99")).source("BOU_SECONDARY")));
            SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_ACCR");
            SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_VAL");
            TreasuryDealData view = ok(() -> deals().retrieveDeal(deal));
            TreasuryDealHolding holding = view.getHolding();
            final BigDecimal amortisedCost = new BigDecimal("98500000").add(view.getLifecycle().getAmortisationAccrued());
            assertThat(holding.getLastFairValue()).isEqualByComparingTo("99000000");
            assertThat(holding.getFairValueAdjustment()).isEqualByComparingTo(new BigDecimal("99000000").subtract(amortisedCost));
            assertThat(view.getValuations()).hasSize(1);
            SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_VAL");
            assertThat(ok(() -> deals().retrieveDeal(deal)).getValuations()).hasSize(1);

            // ECL from the parameters of its rating, to the OCI reserve
            final String rating = ok(() -> deals().retrieveCounterparty(counterparty)).getRating().toUpperCase();
            ok(() -> holdings().updateEclParameter(new PutTreasuryEclParametersRequest().ratingCode(rating).stage(1)
                    .pd12Month(new BigDecimal("1")).pdLifetime(new BigDecimal("5")).lgd(new BigDecimal("45"))));
            final CommandProcessingResult ecl = ok(() -> deals().actOnDeal(deal, "recalculateEcl", new PostTreasuryDealsDealIdRequest()));
            final BigDecimal exposure = new BigDecimal(String.valueOf(ecl.getChanges().get("exposure")));
            assertThat(new BigDecimal(String.valueOf(ecl.getChanges().get("ecl"))))
                    .isEqualByComparingTo(exposure.multiply(new BigDecimal("0.0045")).setScale(2, RoundingMode.HALF_UP));

            // pledged: 40,000,000 of the face encumbered, and the bond cannot be sold until released
            final CommandProcessingResult pledge = ok(() -> deals().actOnDeal(deal, "pledge", new PostTreasuryDealsDealIdRequest()
                    .pledgeeCounterpartyId(pledgee).purpose("CENTRAL_BANK_FACILITY").amount(new BigDecimal("40000000"))));
            assertThat(ok(() -> deals().retrieveDeal(deal)).getHolding().getUnencumbered()).isEqualByComparingTo("60000000");
            assertThat(fail(() -> deals().actOnDeal(deal, "terminate",
                    new PostTreasuryDealsDealIdRequest().proceeds(new BigDecimal("100000000")).reason("Sold"))).getStatus()).isEqualTo(403);
            final TreasuryPortfolioData portfolio = ok(
                    () -> holdings().retrievePortfolio(new RetrievePortfolioQueryParams().currency(CURRENCY)));
            Assertions.assertThat(portfolio.getHoldings().stream().map(TreasuryPortfolioHolding::getDealId).toList()).contains(deal);
            ok(() -> deals().actOnDeal(deal, "releasePledge",
                    new PostTreasuryDealsDealIdRequest().pledgeId(pledge.getSubResourceId()).reason("Facility repaid")));

            // sold: the adjustment and allowance leave with it, the OCI gain is in the realised result
            final CommandProcessingResult sold = ok(() -> deals().actOnDeal(deal, "terminate",
                    new PostTreasuryDealsDealIdRequest().proceeds(new BigDecimal("100500000")).reason("Sold in the secondary market")));
            assertThat(sold.getChanges().get("ociRecycled")).isNotNull();
            view = ok(() -> deals().retrieveDeal(deal));
            holding = view.getHolding();
            assertThat(view.getStatus()).isEqualTo("TERMINATED");
            assertThat(holding.getFairValueAdjustment()).isEqualByComparingTo("0");
            assertThat(holding.getEclAllowance()).isEqualByComparingTo("0");
            Assertions.assertThat(view.getEvents().stream().map(Event::getEventType).toList()).contains("REVALUED", "ECL_CALCULATED",
                    "PLEDGED", "PLEDGE_RELEASED", "ECL_RELEASED", "FAIR_VALUE_RELEASED", "TERMINATED");
        });
    }

    private static Long glId(final Integer accountId) {
        return accountId.longValue();
    }

    private TreasuryDealsApi deals() {
        return fineractClient().create(TreasuryDealsApi.class);
    }

    private TreasuryAccountsApi accounts() {
        return fineractClient().create(TreasuryAccountsApi.class);
    }

    private TreasuryHoldingsApi holdings() {
        return fineractClient().create(TreasuryHoldingsApi.class);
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
