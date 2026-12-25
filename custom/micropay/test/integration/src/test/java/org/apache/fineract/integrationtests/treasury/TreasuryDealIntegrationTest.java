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

import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryDealsApi;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.Event;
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
import org.apache.fineract.client.models.TreasuryDealData;
import org.apache.fineract.client.models.TreasuryExposureData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignJournalEntryHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Treasury deals (P2.1): a money market placement captured, approved, confirmed and settled by different users, within
 * its counterparty's limit, and a second placement refused above it.
 */
public class TreasuryDealIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final long HEAD_OFFICE = 1L;
    private static final String PASSWORD = "A1b2c3d4e5f$";

    private FeignAccountHelper glAccounts;
    private FeignJournalEntryHelper journalEntries;

    @BeforeEach
    void setup() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
        this.glAccounts = new FeignAccountHelper(fineractClient());
        this.journalEntries = new FeignJournalEntryHelper(fineractClient());
    }

    @Test
    void placementIsCapturedApprovedConfirmedAndSettled() {
        final long bankGl = this.glAccounts.createAssetAccount("TRS_DEAL_BANK").getAccountID();
        final long fundGl = this.glAccounts.createAssetAccount("TRS_DEAL_FUND").getAccountID();
        final long placementGl = this.glAccounts.createAssetAccount("TRS_DEAL_PLACED").getAccountID();
        final long receivableGl = this.glAccounts.createAssetAccount("TRS_DEAL_RECV").getAccountID();
        final long incomeGl = this.glAccounts.createIncomeAccount("TRS_DEAL_INCOME").getAccountID();
        final long account = createAccount(bankGl);
        postJournalEntry(bankGl, fundGl, "1000");

        final long counterparty = ok(() -> deals().createCounterparty(new PostTreasuryCounterpartiesRequest().name("Test Bank")
                .shortCode(code("CP")).counterpartyType("BANK").exposureLimit(new BigDecimal("1000")).limitCurrencyCode(CURRENCY)))
                .getResourceId();
        final long type = ok(() -> deals().createDealType(
                new PostTreasuryDealTypesRequest().code(code("MM")).name("Placement").instrumentKind("MONEY_MARKET_PLACEMENT")
                        .principalGlAccountId(placementGl).interestReceivableGlAccountId(receivableGl).interestIncomeGlAccountId(incomeGl)))
                .getResourceId();

        final LocalDate today = Utils.getLocalDateOfTenant();
        final CommandProcessingResult captured = ok(() -> deals().captureDeal(deal(type, counterparty, account, today, "850")));
        assertThat(String.valueOf(captured.getChanges().get("warning"))).contains("85.00%");
        final long dealId = captured.getResourceId();

        final FineractFeignClient approver = userWith("APPROVE_TREASURYDEAL");
        final FineractFeignClient confirmer = userWith("CONFIRM_TREASURYDEAL");
        final FineractFeignClient settler = userWith("SETTLE_TREASURYDEAL");
        assertThat(fail(() -> deals().actOnDeal(dealId, "approve", new PostTreasuryDealsDealIdRequest())).getResponseBody())
                .contains("same.user");
        ok(() -> approver.create(TreasuryDealsApi.class).actOnDeal(dealId, "approve", new PostTreasuryDealsDealIdRequest()));
        ok(() -> confirmer.create(TreasuryDealsApi.class).actOnDeal(dealId, "confirm",
                new PostTreasuryDealsDealIdRequest().confirmationReference("MT320-1")));
        ok(() -> settler.create(TreasuryDealsApi.class).actOnDeal(dealId, "settle", new PostTreasuryDealsDealIdRequest()));

        final TreasuryDealData view = ok(() -> deals().retrieveDeal(dealId));
        assertThat(view.getStatus()).isEqualTo("SETTLED");
        assertThat(view.getSettlementTransactionId()).isEqualTo("TR-DS-" + dealId);
        assertThat(view.getCashflows()).hasSize(2);
        Assertions.assertThat(view.getEvents().stream().map(Event::getEventType).toList()).contains("CAPTURED", "LIMIT_WARNING", "APPROVED",
                "CONFIRMED", "SETTLED");
        assertThat(ok(() -> accounts().retrievePosition(account)).getBalance()).isEqualByComparingTo("150");
        assertThat(ok(() -> deals().retrieveExposure(counterparty)).getExposure()).isEqualByComparingTo("850");

        assertThat(fail(() -> deals().captureDeal(deal(type, counterparty, account, today, "200"))).getResponseBody())
                .contains("limit.exceeded");

        // the settled deal still pays into the account and holds its principal on the deal type's account
        assertThat(fail(() -> accounts().actOnAccount(account, "close")).getResponseBody()).contains("open.deals");
        assertThat(fail(() -> accounts().updateAccount(account, new TreasuryAccountRequest().glAccountId(fundGl))).getResponseBody())
                .contains("open.deals");
        assertThat(fail(() -> accounts().updateAccount(account, new TreasuryAccountRequest().glAccountId(999999999L))).getResponseBody())
                .contains("gl.account.not.found");
        ok(() -> accounts().updateAccount(account, new TreasuryAccountRequest().name("Deal settlement 2")));
        // sent raw, since the client has no body for this call
        Assertions
                .assertThatThrownBy(
                        () -> FeignRawHttpHelper.put("/treasury/deal-types/" + type, "{\"principalGlAccountId\": " + receivableGl + "}"))
                .hasMessageContaining("gl.account.in.use");
        FeignRawHttpHelper.put("/treasury/deal-types/" + type, "{\"name\": \"Placement 2\", \"eclAllowanceGlAccountId\": " + fundGl + "}");
        assertThat(ok(() -> deals().retrieveDealType(type)).getName()).isEqualTo("Placement 2");

        final long unused = createAccount(fundGl);
        assertThat(fail(() -> accounts().updateAccount(unused, new TreasuryAccountRequest().glAccountId(999999999L))).getResponseBody())
                .contains("gl.account.not.found");
        ok(() -> accounts().actOnAccount(unused, "close"));

        final CallFailedRuntimeException wrongDayCount = fail(
                () -> deals().captureDeal(deal(type, counterparty, account, today, "1").dayCount("ACT_364")));
        assertThat(wrongDayCount.getStatus()).isEqualTo(400);
        assertThat(wrongDayCount.getResponseBody()).contains("dayCount");
    }

    /** EUR has no rate until the test enters one, which it cancels at the end. */
    @Test
    void aDealIsConvertedToTheCurrencyOfTheLimit() {
        MicropayCurrencyHelper.ensureSelected("EUR", "UGX");
        final long gl = this.glAccounts.createAssetAccount("TRS_DEAL_EUR").getAccountID();
        final long incomeGl = this.glAccounts.createIncomeAccount("TRS_DEAL_EUR_INC").getAccountID();
        final long account = ok(() -> accounts().createAccount(new TreasuryAccountRequest().code(code("TRS_")).name("Euro")
                .accountType("BANK").glAccountId(gl).officeId(HEAD_OFFICE).currencyCode("EUR"))).getResourceId();
        final long counterparty = ok(() -> deals().createCounterparty(new PostTreasuryCounterpartiesRequest().name("Euro Bank")
                .shortCode(code("CP")).counterpartyType("BANK").exposureLimit(new BigDecimal("5000000")).limitCurrencyCode("UGX")))
                .getResourceId();
        final long type = ok(() -> deals().createDealType(
                new PostTreasuryDealTypesRequest().code(code("MM")).name("Placement").instrumentKind("MONEY_MARKET_PLACEMENT")
                        .principalGlAccountId(gl).interestReceivableGlAccountId(gl).interestIncomeGlAccountId(incomeGl)))
                .getResourceId();
        final LocalDate today = Utils.getLocalDateOfTenant();
        assertThat(fail(() -> deals().captureDeal(deal(type, counterparty, account, today, "1000"))).getResponseBody())
                .contains("limit.rate.missing", "EUR");

        final String rate = FeignRawHttpHelper.post("/treasury/fx-rates",
                "{\"quoteCurrency\": \"EUR\", \"rateDate\": \"" + today + "\", \"rate\": 4000}");
        try {
            final CommandProcessingResult captured = ok(() -> deals().captureDeal(deal(type, counterparty, account, today, "1000")));
            assertThat(String.valueOf(captured.getChanges().get("warning"))).contains("80.00%");
            ok(() -> userWith("APPROVE_TREASURYDEAL").create(TreasuryDealsApi.class).actOnDeal(captured.getResourceId(), "approve",
                    new PostTreasuryDealsDealIdRequest()));

            final TreasuryExposureData exposure = ok(() -> deals().retrieveExposure(counterparty));
            assertThat(exposure.getExposure()).isEqualByComparingTo("4000000");
            assertThat(exposure.getExposureCurrencyCode()).isEqualTo("UGX");
            assertThat(exposure.getDeals().getFirst().getAmount()).isEqualByComparingTo("1000");
            assertThat(fail(() -> deals().captureDeal(deal(type, counterparty, account, today, "251"))).getResponseBody())
                    .contains("limit.exceeded", "5004000", "UGX");
        } finally {
            final long rateId = JsonParser.parseString(rate).getAsJsonObject().get("resourceId").getAsLong();
            FeignRawHttpHelper.post("/treasury/fx-rates/" + rateId + "?command=cancel", "{}");
        }
        assertThat(ok(() -> deals().retrieveExposure(counterparty)).getLimitStatus()).isEqualTo("RATE_MISSING");
    }

    private static PostTreasuryDealsRequest deal(final long type, final long counterparty, final long account, final LocalDate today,
            final String amount) {
        return new PostTreasuryDealsRequest().dealTypeId(type).counterpartyId(counterparty).settlementAccountId(account)
                .tradeDate(today.toString()).valueDate(today.toString()).maturityDate(today.plusDays(90).toString())
                .amount(new BigDecimal(amount)).rate(new BigDecimal("12"));
    }

    private TreasuryDealsApi deals() {
        return fineractClient().create(TreasuryDealsApi.class);
    }

    private TreasuryAccountsApi accounts() {
        return fineractClient().create(TreasuryAccountsApi.class);
    }

    private long createAccount(final long glAccountId) {
        return ok(() -> accounts().createAccount(new TreasuryAccountRequest().code(code("TRS_")).name("Deal settlement").accountType("BANK")
                .glAccountId(glAccountId).officeId(HEAD_OFFICE).currencyCode(CURRENCY))).getResourceId();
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
        this.journalEntries.createJournalEntry(new JournalEntryCommand().amount(value).officeId(HEAD_OFFICE).currencyCode(CURRENCY)
                .locale("en").dateFormat("uuuu-MM-dd").transactionDate(Utils.getLocalDateOfTenant())
                .addDebitsItem(new SingleDebitOrCreditEntryCommand().glAccountId(debitGl).amount(value))
                .addCreditsItem(new SingleDebitOrCreditEntryCommand().glAccountId(creditGl).amount(value)));
    }

    private static String code(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }
}
