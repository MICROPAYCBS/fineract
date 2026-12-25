/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.interbranch;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.infrastructure.interbranch.api.CrossBranchServicingConstants;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A teller with the cross-office permission takes deposits, withdrawals and loan repayments for a customer of another
 * branch while cross-branch servicing is on. The cash lands in the teller's branch, the account's entries in its own.
 */
public class CrossBranchTellerTransactionIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"dd MMMM yyyy\"";
    private static final String START = "01 June 2024";
    private static final String[] TELLER = { "DEPOSIT_SAVINGSACCOUNT", "WITHDRAWAL_SAVINGSACCOUNT", "FORCE_WITHDRAWAL_SAVINGSACCOUNT",
            "REPAYMENT_LOAN", "GOODWILLCREDIT_LOAN", "WRITEOFF_LOAN" };

    private Long home;
    private Long other;
    private Long client;
    private String crossTeller;
    private String plainTeller;
    private Account cash;
    private Account liability;
    private Account income;
    private Account expense;
    private Long portfolio;
    private Long clearing;
    private long paymentType;

    @BeforeAll
    void createBranches() {
        servicing(true);
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        home = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        other = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        client = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(home)).getClientId();
        crossTeller = user(other, Stream.concat(Stream.of(TELLER), Stream.of("TRANSACT_CROSSOFFICE")).toArray(String[]::new));
        plainTeller = user(other, TELLER);

        final FeignAccountHelper accounts = new FeignAccountHelper(fineractClient());
        cash = accounts.createAssetAccount(name("Branch cash "));
        liability = accounts.createLiabilityAccount(name("Branch savings "));
        income = accounts.createIncomeAccount(name("Branch income "));
        expense = accounts.createExpenseAccount(name("Branch expense "));
        portfolio = id(accounts.createAssetAccount(name("Branch loans ")));
        paymentType = json(FeignRawHttpHelper.post("/paymenttypes",
                "{\"name\": \"" + name("Mobile ") + "\", \"description\": \"d\", \"isCashPayment\": false, \"position\": 1}"))
                .get("resourceId").getAsLong();
        clearing = id(accounts.createLiabilityAccount(name("Branch clearing ")));
        FeignRawHttpHelper.post("/interbranch/rules",
                "{\"leftOfficeId\": " + home + ", \"rightOfficeId\": " + other + ", \"glAccountId\": " + clearing + "}");
    }

    @Test
    void depositsAndWithdrawalsOfAnotherBranchBookTheCashInTheTellersBranch() {
        final Long savings = savings();

        savingsCommand(savings, "deposit", 100, crossTeller);
        savingsCommand(savings, "withdrawal", 30, crossTeller);

        Assertions.assertThat(json(FeignRawHttpHelper.get("/savingsaccounts/" + savings)).getAsJsonObject("summary").get("accountBalance")
                .getAsBigDecimal()).isEqualByComparingTo("70");
        final Map<String, Integer> books = books("savingsId=" + savings);
        Assertions.assertThat(books).isEqualTo(new TreeMap<>(
                Map.of(at(other, id(cash)), -70, at(other, clearing), 70, at(home, clearing), -70, at(home, id(liability)), 70)));
    }

    @Test
    void repaymentsOfAnotherBranchKeepTheCashThereWhenTheLoanIsReprocessed() {
        final Long loan = loan();

        final long repayment = json(loanCommand(loan, "repayment", 60, "15 July 2024", crossTeller)).get("resourceId").getAsLong();
        Assertions.assertThat(books("loanId=" + loan)).containsEntry(at(other, id(cash)), -60).containsEntry(at(other, clearing), 60)
                .containsEntry(at(home, clearing), -60);

        // takes the interest of the first instalment, so the later repayment is replaced by one that
        // pays principal only
        FeignRawHttpHelper.post("/loans/" + loan + "/transactions?command=repayment", repayment(50, "10 July 2024"));

        Assertions.assertThat(replacedWithoutInterest(loan, repayment)).isTrue();
        final Map<String, Integer> books = books("loanId=" + loan);
        Assertions.assertThat(books).containsEntry(at(other, id(cash)), -60).containsEntry(at(other, clearing), 60)
                .containsEntry(at(home, clearing), -60).containsEntry(at(home, id(cash)), 1000 - 50);
    }

    @Test
    void withoutThePermissionOrTheSettingAnotherBranchIsRefused() {
        final Long savings = savings();
        final Long loan = loan();
        savingsCommand(savings, "deposit", 100, crossTeller);

        assertRefused(savings, loan, plainTeller);
        servicing(false);
        try {
            assertRefused(savings, loan, crossTeller);
        } finally {
            servicing(true);
        }
    }

    @Test
    void otherActionsStayWithTheOwnBranch() {
        final Long savings = savings();
        final Long loan = loan();
        savingsCommand(savings, "deposit", 100, crossTeller);

        forbidden(() -> savingsCommand(savings, "force-withdrawal", 10, crossTeller));
        forbidden(() -> loanCommand(loan, "goodwillCredit", 10, "15 July 2024", crossTeller));
        forbidden(() -> FeignRawHttpHelper.post("/loans/" + loan + "/transactions?command=writeoff",
                "{\"transactionDate\": \"15 July 2024\", " + DATES + "}", crossTeller, PASSWORD));
    }

    private static boolean replacedWithoutInterest(final Long loan, final long repayment) {
        for (JsonElement item : json(FeignRawHttpHelper.get("/loans/" + loan + "?associations=transactions"))
                .getAsJsonArray("transactions")) {
            final JsonObject transaction = item.getAsJsonObject();
            if (transaction.get("id").getAsLong() > repayment && transaction.get("amount").getAsInt() == 60) {
                return transaction.get("interestPortion").getAsBigDecimal().signum() == 0;
            }
        }
        return false;
    }

    private void assertRefused(final Long savings, final Long loan, final String teller) {
        forbidden(() -> savingsCommand(savings, "deposit", 10, teller));
        forbidden(() -> savingsCommand(savings, "withdrawal", 10, teller));
        forbidden(() -> loanCommand(loan, "repayment", 10, "15 July 2024", teller));
    }

    private static void forbidden(final Runnable call) {
        Assertions.assertThatThrownBy(call::run).hasMessageContaining("HTTP 403").hasMessageContaining("error.msg.not.authorized");
    }

    private void savingsCommand(final Long savings, final String command, final int amount, final String teller) {
        FeignRawHttpHelper.post("/savingsaccounts/" + savings + "/transactions?command=" + command, repayment(amount, "15 July 2024"),
                teller, PASSWORD);
    }

    private String loanCommand(final Long loan, final String command, final int amount, final String date, final String teller) {
        return FeignRawHttpHelper.post("/loans/" + loan + "/transactions?command=" + command, repayment(amount, date), teller, PASSWORD);
    }

    private String repayment(final int amount, final String date) {
        return "{\"transactionAmount\": " + amount + ", \"paymentTypeId\": " + paymentType + ", \"transactionDate\": \"" + date + "\", "
                + DATES + "}";
    }

    /** What the entries add up to per branch and GL account, credits positive, without those that end at 0. */
    private static Map<String, Integer> books(final String filter) {
        final Map<String, Integer> books = new TreeMap<>();
        for (JsonElement item : json(FeignRawHttpHelper.get("/journalentries?limit=1000&" + filter)).getAsJsonArray("pageItems")) {
            final JsonObject entry = item.getAsJsonObject();
            final int amount = entry.get("amount").getAsBigDecimal().setScale(0, RoundingMode.UNNECESSARY).intValue();
            final boolean credit = "CREDIT".equals(entry.getAsJsonObject("entryType").get("value").getAsString());
            books.merge(at(entry.get("officeId").getAsLong(), entry.get("glAccountId").getAsLong()), credit ? amount : -amount,
                    Integer::sum);
        }
        books.values().removeIf(total -> total == 0);
        return books;
    }

    private static String at(final Long office, final Long account) {
        return office + "/" + account;
    }

    private Long savings() {
        final Long product = new FeignSavingsProductHelper(fineractClient()).createSavingsProduct(SavingsRequestBuilders
                .withCashBasedAccounting(SavingsRequestBuilders.defaultSavingsProduct(), cash, liability, income, expense)).getResourceId();
        return new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(client, product, START);
    }

    /** 1000 over four months at 1% a month flat: 10 interest in each instalment. */
    private Long loan() {
        final String terms = "\"numberOfRepayments\": 4, \"repaymentEvery\": 1, \"repaymentFrequencyType\": 2, "
                + "\"interestRatePerPeriod\": 1, \"amortizationType\": 1, \"interestType\": 1, \"interestCalculationPeriodType\": 1, "
                + "\"transactionProcessingStrategyCode\": \"mifos-standard-strategy\", " + DATES;
        final long product = json(FeignRawHttpHelper.post("/loanproducts",
                "{\"name\": \"" + name("Branch loan ") + "\", \"shortName\": \"" + Utils.uniqueRandomStringGenerator("", 4)
                        + "\", \"currencyCode\": \"USD\", \"digitsAfterDecimal\": 2, "
                        + "\"inMultiplesOf\": 0, \"principal\": 1000, \"interestRateFrequencyType\": 2, \"daysInMonthType\": 30, "
                        + "\"daysInYearType\": 360, \"isInterestRecalculationEnabled\": false, \"accountingRule\": 2, "
                        + "\"fundSourceAccountId\": " + id(cash) + ", \"loanPortfolioAccountId\": " + portfolio
                        + ", \"transfersInSuspenseAccountId\": " + id(cash) + ", \"interestOnLoanAccountId\": " + id(income)
                        + ", \"incomeFromFeeAccountId\": " + id(income) + ", \"incomeFromPenaltyAccountId\": " + id(income)
                        + ", \"incomeFromRecoveryAccountId\": " + id(income) + ", \"writeOffAccountId\": " + id(expense)
                        + ", \"overpaymentLiabilityAccountId\": " + id(liability) + ", " + terms + "}"))
                .get("resourceId").getAsLong();
        final long loan = json(FeignRawHttpHelper.post("/loans",
                "{\"clientId\": " + client + ", \"productId\": " + product + ", \"loanType\": \"individual\", \"principal\": 1000, "
                        + "\"loanTermFrequency\": 4, \"loanTermFrequencyType\": 2, \"submittedOnDate\": \"" + START
                        + "\", \"expectedDisbursementDate\": \"" + START + "\", " + terms + "}"))
                .get("loanId").getAsLong();
        FeignRawHttpHelper.post("/loans/" + loan + "?command=approve", "{\"approvedOnDate\": \"" + START + "\", " + DATES + "}");
        FeignRawHttpHelper.post("/loans/" + loan + "?command=disburse",
                "{\"actualDisbursementDate\": \"" + START + "\", \"transactionAmount\": 1000, " + DATES + "}");
        return loan;
    }

    private void servicing(final boolean enabled) {
        ok(() -> fineractClient().globalConfiguration().updateConfigurationByName(
                CrossBranchServicingConstants.ENABLE_CROSS_BRANCH_SERVICING, new PutGlobalConfigurationsRequest().enabled(enabled)));
    }

    private String user(final Long office, final String... permissions) {
        final Long role = ok(() -> fineractClient().roles().createRole(new PostRolesRequest().name(name("TELLER_")).description("d")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest given = new PutRolesRoleIdPermissionsRequest();
        for (String permission : permissions) {
            given.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(role, given));
        final String username = Utils.uniqueRandomStringGenerator("teller_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Branch")
                        .lastname("Teller").email(username + "@test.example.org").officeId(office).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }

    private static Long id(final Account account) {
        return account.getAccountID().longValue();
    }

    private static String name(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
