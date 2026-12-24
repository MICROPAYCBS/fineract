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
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryDealsApi;
import org.apache.fineract.client.models.CommandProcessingResult;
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
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A stress test of a branch with cash, two placements and a payment due in five days: the one held for trading is sold,
 * so it counts as capacity once; the one held to maturity still pays in. The branch survives 7.09 days, and the
 * contingency funding plan's trigger opens, is worked through and closed.
 */
public class TreasuryStressIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String TODAY = "2026-03-02";

    /** The endpoints whose bodies the generated client leaves out, and the run read as plain JSON. */
    interface StressCommands {

        @RequestLine("POST /v1/treasury/{path}")
        @Headers("Content-Type: application/json")
        CommandProcessingResult create(@Param("path") String path, Map<String, Object> body);

        @RequestLine("PUT /v1/treasury/{path}/{id}")
        @Headers("Content-Type: application/json")
        CommandProcessingResult update(@Param("path") String path, @Param("id") Long id, Map<String, Object> body);

        @RequestLine("POST /v1/treasury/{path}/{id}?command={command}")
        @Headers("Content-Type: application/json")
        CommandProcessingResult act(@Param("path") String path, @Param("id") Long id, @Param("command") String command,
                Map<String, Object> body);

        @RequestLine("GET /v1/treasury/runs/{id}/stress")
        Map<String, Object> stress(@Param("id") Long id);

        @RequestLine("GET /v1/treasury/cfp/activations?status={status}")
        List<Map<String, Object>> activations(@Param("status") String status);

        @RequestLine("GET /v1/treasury/cfp/summary")
        Map<String, Object> summary();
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
    void aBranchThatRunsOutOfCashOpensItsContingencyPlan() {
        new FeignBusinessDateHelper(fineractClient()).runAt("02 March 2026", "dd MMMM yyyy", () -> {
            // 1,000 in the bank, of which 600 is placed for trading and 200 to maturity on the 6th; 1,300 to pay on the
            // 7th
            settledPlacements();
            ok(() -> commands().create("ladder-items", Map.of("name", "IT payment", "direction", "OUTFLOW", "amount", 1300, "currencyCode",
                    CURRENCY, "officeId", this.office, "oneOffDate", "2026-03-07", "activeFrom", TODAY)));
            final Long ruleSet = ruleSet();
            final String scenarioCode = code("IT_SCENARIO_").toUpperCase();
            final Long scenario = ok(() -> commands().create("scenarios", Map.of("code", scenarioCode, "name", "IT scenario",
                    "scenarioType", "IDIOSYNCRATIC", "effectiveDate", "2020-01-01", "shocks",
                    List.of(Map.of("type", "MULTIPLY", "label", "Collections at 70%", "source", "LOANS", "side", "INFLOW", "factor", 70)))))
                    .getResourceId();
            final Long trigger = ok(() -> commands().create("cfp/triggers",
                    Map.of("code", code("IT_TRIGGER_").toUpperCase(), "name", "IT survival", "conditionType", "SURVIVAL_BELOW",
                            "survivalDays", 30, "scenarioCode", scenarioCode, "stage", "ALERT", "actions",
                            List.of(Map.of("description", "Call the placement", "ownerUserId", 1), Map.of("description", "Convene ALCO")))))
                    .getResourceId();
            ok(() -> commands().create("runs",
                    Map.of("type", "LADDER", "asOfDate", TODAY, "currencyCode", CURRENCY, "officeId", this.office, "ruleSetId", ruleSet)));
            assertThat(fail(() -> stressRun(scenario)).getStatus()).as("a draft scenario").isEqualTo(403);
            ok(() -> commands().act("scenarios", scenario, "activate", Map.of()));
            ok(() -> commands().act("cfp/triggers", trigger, "activate", Map.of()));
            try {
                final Long run = stressRun(scenario);
                final Map<String, Object> result = ok(() -> commands().stress(run));
                assertThat(eligible(result, "TRADING")).isEqualByComparingTo("600");
                assertThat(eligible(result, "FOR_SALE")).as("the placement is held for trading").isEqualByComparingTo("0");
                assertThat(stressedDeals(result, "D8")).as("held to maturity, so its 200 and interest still come in")
                        .isEqualByComparingTo("200.26");
                assertThat(stressedDeals(result, "REST")).as("sold, so it does not also mature").isEqualByComparingTo("0");
                // 800 at the start of day 2, 299.74 short at the end of day 8: 2 + 7 x 800 / 1,099.74
                assertThat(decimal(result.get("survivalDays"))).isEqualByComparingTo("7.09");

                Map<String, Object> activation = openActivation(trigger);
                assertThat(activation.get("stage")).isEqualTo("ALERT");
                stressRun(scenario);
                activation = openActivation(trigger);
                assertThat(decimal(activation.get("occurrences"))).as("a rerun is the same event").isEqualByComparingTo("2");

                final Long activationId = decimal(activation.get("id")).longValue();
                final Long action = decimal(list(activation, "actions").getFirst().get("id")).longValue();
                final CommandProcessingResult done = ok(() -> commands().act("cfp/activations", activationId, "complete-action",
                        Map.of("actionId", action, "comment", "Called")));
                assertThat(decimal(done.getChanges().get("openActions"))).isEqualByComparingTo("1");
                assertThat(fail(() -> commands().act("cfp/activations", activationId, "complete-action", Map.of("actionId", action)))
                        .getStatus()).as("already done").isEqualTo(403);
                ok(() -> commands().act("cfp/activations", activationId, "close", Map.of("comment", "Funded")));
                Assertions.assertThat(openActivations(trigger)).isEmpty();
                stressRun(scenario);
                assertThat(decimal(openActivation(trigger).get("id")).longValue()).as("still short after closing")
                        .isNotEqualTo(activationId);
            } finally {
                ok(() -> commands().act("cfp/triggers", trigger, "deactivate", Map.of()));
                ok(() -> commands().act("scenarios", scenario, "deactivate", Map.of()));
                openActivations(trigger).forEach(a -> ok(() -> commands().act("cfp/activations", decimal(a.get("id")).longValue(), "close",
                        Map.of("comment", "Test over"))));
            }
        });
    }

    @Test
    void aFundingLineIsInThePlanUntilItIsClosed() {
        final String lineCode = code("IT_LINE_").toUpperCase();
        final BigDecimal before = totalAvailable();
        final Long line = ok(() -> commands().create("funding-lines", Map.of("code", lineCode, "name", "IT line", "sourceType",
                "COMMITTED_LINE_RECEIVED", "currencyCode", CURRENCY, "committedAmount", 500, "drawnAmount", 120, "daysToAccess", 5)))
                .getResourceId();
        assertThat(totalAvailable().subtract(before)).isEqualByComparingTo("380");
        ok(() -> commands().update("funding-lines", line, Map.of("drawnAmount", 200)));
        assertThat(totalAvailable().subtract(before)).isEqualByComparingTo("300");
        ok(() -> commands().update("funding-lines", line, Map.of("status", "CLOSED")));
        assertThat(totalAvailable()).isEqualByComparingTo(before);
    }

    @Test
    void anUnknownStatusOrOwner() {
        Assertions.assertThat(ok(() -> commands().activations("SHUT"))).isEmpty();
        assertThat(fail(() -> commands().create("cfp/triggers",
                Map.of("code", code("IT_TRIGGER_").toUpperCase(), "name", "IT", "conditionType", "MANUAL", "stage", "WATCH", "actions",
                        List.of(Map.of("description", "Nobody's", "ownerUserId", 99999999)))))
                .getDeveloperMessage()).contains("User 99999999 does not exist");
    }

    private Long stressRun(final Long scenario) {
        return commands().create("runs",
                Map.of("type", "STRESS", "asOfDate", TODAY, "currencyCode", CURRENCY, "officeId", this.office, "scenarioId", scenario))
                .getResourceId();
    }

    /** Placements split by accounting classification, as BOU_FI_2023 splits government bonds. */
    private Long ruleSet() {
        final Long id = ok(() -> commands().create("rule-sets",
                Map.of("code", code("IT_RULES_").toUpperCase(), "name", "IT rules", "effectiveDate", "2020-01-01", "buckets",
                        List.of(Map.of("code", "ON", "label", "Overnight", "fromDay", 0, "toDay", 1), Map.of("code", "D8", "label",
                                "To 8 days", "fromDay", 2, "toDay", 8), Map.of("code", "REST", "label", "Beyond", "fromDay", 9)),
                        "assetClasses",
                        List.of(Map.of("code", "TRADING", "label", "Held for trading", "instrumentKinds", List.of("MONEY_MARKET_PLACEMENT"),
                                "classifications", List.of("FVTPL")),
                                Map.of("code", "FOR_SALE", "label", "Available for sale", "instrumentKinds",
                                        List.of("MONEY_MARKET_PLACEMENT"), "classifications", List.of("FVOCI"), "haircut", 10)))))
                .getResourceId();
        assertThat(fail(() -> commands().act("rule-sets", id, "activate", Map.of())).getStatus()).as("by who made it").isEqualTo(403);
        final StressCommands other = userWith("ACTIVATE_TREASURYRULESET").create(StressCommands.class);
        ok(() -> other.act("rule-sets", id, "activate", Map.of()));
        return id;
    }

    private void settledPlacements() {
        final Long bankGl = this.glAccounts.createAssetAccount("TRS_ST_BANK").getAccountID().longValue();
        final Long placedGl = this.glAccounts.createAssetAccount("TRS_ST_PLACED").getAccountID().longValue();
        final Long receivableGl = this.glAccounts.createAssetAccount("TRS_ST_RECV").getAccountID().longValue();
        final Long incomeGl = this.glAccounts.createIncomeAccount("TRS_ST_INCOME").getAccountID().longValue();
        final Long settlement = ok(
                () -> fineractClient().create(TreasuryAccountsApi.class).createAccount(new TreasuryAccountRequest().code(code("TRS_"))
                        .name("IT settlement").accountType("BANK").glAccountId(bankGl).officeId(this.office).currencyCode(CURRENCY)))
                .getResourceId();
        final BigDecimal value = new BigDecimal("1000");
        ok(() -> fineractClient().journalEntries().createGLJournalEntry("",
                new JournalEntryCommand().officeId(this.office).currencyCode(CURRENCY).locale("en").dateFormat("uuuu-MM-dd")
                        .transactionDate(LocalDate.parse(TODAY))
                        .debits(List.of(new SingleDebitOrCreditEntryCommand().glAccountId(bankGl).amount(value)))
                        .credits(List.of(new SingleDebitOrCreditEntryCommand().glAccountId(incomeGl).amount(value)))));
        final Long counterparty = ok(() -> deals().createCounterparty(
                new PostTreasuryCounterpartiesRequest().name("Stress bank").shortCode(code("CP")).counterpartyType("BANK")))
                .getResourceId();
        final Long type = ok(() -> deals().createDealType(
                new PostTreasuryDealTypesRequest().code(code("MM")).name("Placement").instrumentKind("MONEY_MARKET_PLACEMENT")
                        .principalGlAccountId(placedGl).interestReceivableGlAccountId(receivableGl).interestIncomeGlAccountId(incomeGl)))
                .getResourceId();
        final TreasuryDealsApi approver = userWith("APPROVE_TREASURYDEAL").create(TreasuryDealsApi.class);
        final TreasuryDealsApi confirmer = userWith("CONFIRM_TREASURYDEAL").create(TreasuryDealsApi.class);
        final TreasuryDealsApi settler = userWith("SETTLE_TREASURYDEAL").create(TreasuryDealsApi.class);
        final PostTreasuryDealsRequest placement = new PostTreasuryDealsRequest().dealTypeId(type).counterpartyId(counterparty)
                .settlementAccountId(settlement).tradeDate(TODAY).valueDate(TODAY).rate(new BigDecimal("12"));
        settle(placement.maturityDate("2026-03-30").amount(new BigDecimal("600")).classification("FVTPL"), approver, confirmer, settler);
        settle(placement.maturityDate("2026-03-06").amount(new BigDecimal("200")).classification("AMORTISED_COST"), approver, confirmer,
                settler);
    }

    private void settle(final PostTreasuryDealsRequest request, final TreasuryDealsApi approver, final TreasuryDealsApi confirmer,
            final TreasuryDealsApi settler) {
        final Long deal = ok(() -> deals().captureDeal(request)).getResourceId();
        ok(() -> approver.actOnDeal(deal, "approve", new PostTreasuryDealsDealIdRequest()));
        ok(() -> confirmer.actOnDeal(deal, "confirm", new PostTreasuryDealsDealIdRequest().confirmationReference("C1")));
        ok(() -> settler.actOnDeal(deal, "settle", new PostTreasuryDealsDealIdRequest()));
    }

    private Map<String, Object> openActivation(final Long trigger) {
        final List<Map<String, Object>> open = openActivations(trigger);
        Assertions.assertThat(open).hasSize(1);
        return open.getFirst();
    }

    private List<Map<String, Object>> openActivations(final Long trigger) {
        return ok(() -> commands().activations("OPEN")).stream().filter(a -> trigger.equals(decimal(a.get("triggerId")).longValue()))
                .toList();
    }

    private BigDecimal totalAvailable() {
        return list(ok(() -> commands().summary()), "currencies").stream().filter(c -> CURRENCY.equals(c.get("currencyCode")))
                .map(c -> decimal(c.get("totalAvailable"))).findFirst().orElseThrow();
    }

    private static BigDecimal eligible(final Map<String, Object> stress, final String assetClass) {
        return list(stress, "capacity").stream().filter(c -> assetClass.equals(c.get("reference")))
                .map(c -> decimal(c.get("eligibleAmount"))).findFirst().orElseThrow();
    }

    private static BigDecimal stressedDeals(final Map<String, Object> stress, final String bucket) {
        return list(stress, "lines").stream().filter(l -> "DEALS".equals(l.get("source")) && bucket.equals(l.get("bucketCode")))
                .map(l -> decimal(l.get("stressedAmount"))).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(final Map<String, Object> json, final String name) {
        return (List<Map<String, Object>>) json.get(name);
    }

    private static BigDecimal decimal(final Object value) {
        return value == null ? null : new BigDecimal(String.valueOf(value));
    }

    private TreasuryDealsApi deals() {
        return fineractClient().create(TreasuryDealsApi.class);
    }

    private StressCommands commands() {
        return fineractClient().create(StressCommands.class);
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
