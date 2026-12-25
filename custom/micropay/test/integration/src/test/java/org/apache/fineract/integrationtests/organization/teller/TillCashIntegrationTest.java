/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.organization.teller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignStaffHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a till holds, who may move its cash and on which dates. */
public class TillCashIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final String CASHIER_REQUIRED = "require-cashier-for-cash-transactions";
    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"";
    private static final String[] TELLER = { "REPAYMENT_LOAN", "CREDITBALANCEREFUND_LOAN" };
    private static final String[] SUPERVISOR = { "ALLOCATECASHTOCASHIER_TELLER", "SETTLECASHFROMCASHIER_TELLER", "ALLOCATECASHIER_TELLER",
            "CREATE_TELLER", "READ_TELLER", "ALL_FUNCTIONS_READ" };

    private Long home;
    private Long other;
    private Long client;
    private long note;
    private long cash;

    @BeforeAll
    void createBranches() {
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        home = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        other = offices.createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        client = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(home)).getClientId();
        note = oneDollarNote();
        cash = id(FeignRawHttpHelper.post("/paymenttypes",
                "{\"name\": \"" + name("Cash ") + "\", \"description\": \"d\", \"isCashPayment\": true, \"position\": 1}"));
    }

    @Test
    void cashSettledOnTheLastDayLeavesTheTill() {
        final long teller = teller(home);
        final long cashier = cashier(teller, staff(home), "2024-07-01", "2024-07-10");
        move(teller, cashier, "allocate", 100, "2024-07-01", null);
        move(teller, cashier, "settle", 40, "2024-07-10", null);
        assertThat(held(teller, cashier)).isEqualByComparingTo("60");

        assertThatThrownBy(() -> ok(() -> fineractClient().tellerCashManagement().deleteCashierForTeller(teller, cashier)))
                .as("its cash transactions would go with it").hasMessageContaining("error.msg.cashier.has.transactions");
        assertThat(held(teller, cashier)).isEqualByComparingTo("60");
    }

    @Test
    void aRepaymentStaysInTheTillThatTookItWhenTheLoanIsReprocessed() {
        // the cashiers were on duty in 2024, not today
        final boolean required = json(FeignRawHttpHelper.get("/configurations/name/" + CASHIER_REQUIRED)).get("enabled").getAsBoolean();
        requireCashier(false);
        try {
            checkReprocessedRepayments();
        } finally {
            requireCashier(required);
        }
    }

    private static void requireCashier(final boolean enabled) {
        FeignRawHttpHelper.put("/configurations/name/" + CASHIER_REQUIRED, "{\"enabled\": " + enabled + "}");
    }

    private void checkReprocessedRepayments() {
        final long teller = teller(home);
        final Long maryStaff = staff(home);
        final Long johnStaff = staff(home);
        final long mary = cashier(teller, maryStaff, "2024-07-01", "2024-07-20");
        final long maryLater = cashier(teller, maryStaff, "2024-07-21", "2024-07-31");
        final long john = cashier(teller, johnStaff, "2024-07-01", "2024-07-31");
        final String maryUser = user(home, maryStaff, TELLER);
        final String johnUser = user(home, johnStaff, TELLER);
        final Long loan = loan();

        final long taken = id(repay(loan, 60, "2024-07-15", maryUser));
        repay(loan, 7, "2024-07-21", maryUser);
        // takes the interest of the first instalment, so the later repayments are replaced
        repay(loan, 50, "2024-07-10", johnUser);

        assertThat(replaced(loan, taken)).isTrue();
        assertThat(held(teller, mary)).isEqualByComparingTo("60");
        assertThat(held(teller, maryLater)).as("the day after the first assignment counts once").isEqualByComparingTo("7");
        assertThat(held(teller, john)).isEqualByComparingTo("50");

        repay(loan, 1100, "2024-07-22", johnUser);
        FeignRawHttpHelper.post("/loans/" + loan + "/transactions?command=creditBalanceRefund", amount(20, "2024-07-23"), johnUser,
                PASSWORD);
        assertThat(held(teller, john)).as("cash given back leaves the till").isEqualByComparingTo("1130");
    }

    @Test
    void aSupervisorOnlyReachesTheTillsOfTheirBranch() {
        final long theirs = teller(other);
        final long cashier = cashier(theirs, staff(other), "2024-07-01", "2024-07-31");
        final long own = teller(home);
        final String supervisor = user(home, staff(home), SUPERVISOR);

        assertThatThrownBy(() -> move(theirs, cashier, "allocate", 10, "2024-07-02", supervisor)).hasMessageContaining("HTTP 403");
        assertThatThrownBy(() -> move(theirs, cashier, "settle", 10, "2024-07-02", supervisor)).hasMessageContaining("HTTP 403");
        assertThatThrownBy(() -> move(own, cashier, "allocate", 10, "2024-07-02", supervisor)).as("not a cashier of that teller")
                .hasMessageContaining("HTTP 404");
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/tellers", tellerBody(other), supervisor, PASSWORD))
                .hasMessageContaining("HTTP 403");
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/tellers/" + theirs + "/cashiers",
                cashierBody(staff(other), "2024-07-01", "2024-07-31"), supervisor, PASSWORD)).hasMessageContaining("HTTP 403");
        final FineractFeignClient reads = FineractFeignClientHelper.createNewFineractFeignClient(supervisor, PASSWORD);
        assertThatThrownBy(() -> ok(() -> reads.tellerCashManagement().retrieveOneCashierForTeller(theirs, cashier)))
                .hasMessageContaining("404");
        assertThat(ok(() -> reads.tellerCashManagement().retrieveOneTeller(own)).getId()).isEqualTo(own);

        final JsonArray tellers = JsonParser.parseString(FeignRawHttpHelper.get("/tellers?officeId=" + other)).getAsJsonArray();
        assertThat(tellers.size()).isPositive();
        for (JsonElement item : tellers) {
            assertThat(item.getAsJsonObject().get("officeId").getAsLong()).isEqualTo(other);
        }
    }

    @Test
    void cashIsNotMovedInAClosedPeriodOrInTheFuture() {
        final Long branch = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final long teller = teller(branch);
        final long cashier = cashier(teller, staff(branch), "2024-07-01", "2099-07-31");
        FeignRawHttpHelper.post("/glclosures",
                "{\"officeId\": " + branch + ", \"closingDate\": \"2024-07-05\", \"comments\": \"c\", " + DATES + "}");

        move(teller, cashier, "allocate", 100, "2024-07-06", null);
        for (String command : List.of("allocate", "settle")) {
            assertThatThrownBy(() -> move(teller, cashier, command, 10, "2024-07-05", null))
                    .hasMessageContaining("error.msg.till.accounting.closed");
            assertThatThrownBy(() -> move(teller, cashier, command, 10, "2099-01-01", null))
                    .hasMessageContaining("error.msg.till.date.in.the.future");
        }
        assertThat(held(teller, cashier)).isEqualByComparingTo("100");
    }

    // ---- requests

    private static String repay(final Long loan, final int amount, final String date, final String user, final long type) {
        return FeignRawHttpHelper.post("/loans/" + loan + "/transactions?command=repayment", amount(amount, date, type), user, PASSWORD);
    }

    private String repay(final Long loan, final int amount, final String date, final String user) {
        return repay(loan, amount, date, user, cash);
    }

    private String amount(final int amount, final String date) {
        return amount(amount, date, cash);
    }

    private static String amount(final int amount, final String date, final long type) {
        return "{\"transactionAmount\": " + amount + ", \"paymentTypeId\": " + type + ", \"transactionDate\": \"" + date + "\", " + DATES
                + "}";
    }

    private void move(final long teller, final long cashier, final String command, final int amount, final String date, final String user) {
        final String path = "/tellers/" + teller + "/cashiers/" + cashier + "/" + command;
        final String body = "{\"currencyCode\": \"USD\", \"txnAmount\": " + amount + ", \"txnDate\": \"" + date
                + "\", \"txnNote\": \"n\", \"legalTenderLines\": [{\"legalTenderId\": " + note + ", \"quantity\": " + amount + "}], "
                + DATES + "}";
        if (user == null) {
            FeignRawHttpHelper.post(path, body);
        } else {
            FeignRawHttpHelper.post(path, body, user, PASSWORD);
        }
    }

    private static BigDecimal held(final long teller, final long cashier) {
        return json(FeignRawHttpHelper
                .get("/tellers/" + teller + "/cashiers/" + cashier + "/summaryandtransactions?currencyCode=USD&offset=0&limit=50"))
                .get("netCash").getAsBigDecimal();
    }

    private static boolean replaced(final Long loan, final long repayment) {
        for (JsonElement item : json(FeignRawHttpHelper.get("/loans/" + loan + "?associations=transactions"))
                .getAsJsonArray("transactions")) {
            final JsonObject transaction = item.getAsJsonObject();
            if (transaction.get("id").getAsLong() > repayment && transaction.get("amount").getAsInt() == 60) {
                return true;
            }
        }
        return false;
    }

    // ---- set-up

    private static long oneDollarNote() {
        final JsonElement notes = JsonParser.parseString(FeignRawHttpHelper.get("/currencies/USD/legal-tenders"));
        for (JsonElement item : notes.isJsonArray() ? notes.getAsJsonArray() : new JsonArray()) {
            if (item.getAsJsonObject().get("value").getAsBigDecimal().compareTo(BigDecimal.ONE) == 0) {
                return item.getAsJsonObject().get("id").getAsLong();
            }
        }
        return id(FeignRawHttpHelper.post("/currencies/USD/legal-tenders", "{\"value\": 1, \"tenderType\": 1, \"label\": \"1 USD note\", "
                + "\"displayOrder\": 1, \"isActive\": true, \"locale\": \"en\"}"));
    }

    private Long staff(final Long office) {
        return new FeignStaffHelper(fineractClient()).createStaff(office, "01 January 2020").getResourceId();
    }

    private static long teller(final Long office) {
        return id(FeignRawHttpHelper.post("/tellers", tellerBody(office)));
    }

    private static String tellerBody(final Long office) {
        return "{\"officeId\": " + office + ", \"name\": \"" + name("Till ") + "\", \"description\": \"d\", \"startDate\": \"2020-01-01\", "
                + "\"status\": 300, " + DATES + "}";
    }

    private static long cashier(final long teller, final Long staff, final String from, final String to) {
        FeignRawHttpHelper.post("/tellers/" + teller + "/cashiers", cashierBody(staff, from, to));
        long cashier = 0;
        for (JsonElement item : json(FeignRawHttpHelper.get("/tellers/" + teller + "/cashiers")).getAsJsonArray("cashiers")) {
            if (staff.equals(item.getAsJsonObject().get("staffId").getAsLong())) {
                cashier = Math.max(cashier, item.getAsJsonObject().get("id").getAsLong());
            }
        }
        return cashier;
    }

    private static String cashierBody(final Long staff, final String from, final String to) {
        return "{\"staffId\": " + staff + ", \"startDate\": \"" + from + "\", \"endDate\": \"" + to
                + "\", \"isFullDay\": true, \"description\": \"d\", " + DATES + "}";
    }

    /** 1000 over four months at 1% a month flat: 10 interest in each instalment. */
    private Long loan() {
        final String terms = "\"numberOfRepayments\": 4, \"repaymentEvery\": 1, \"repaymentFrequencyType\": 2, "
                + "\"interestRatePerPeriod\": 1, \"amortizationType\": 1, \"interestType\": 1, \"interestCalculationPeriodType\": 1, "
                + "\"transactionProcessingStrategyCode\": \"mifos-standard-strategy\", " + DATES;
        final long product = id(FeignRawHttpHelper.post("/loanproducts",
                "{\"name\": \"" + name("Till loan ") + "\", \"shortName\": \"" + Utils.uniqueRandomStringGenerator("", 4)
                        + "\", \"currencyCode\": \"USD\", \"digitsAfterDecimal\": 2, \"inMultiplesOf\": 0, \"principal\": 1000, "
                        + "\"interestRateFrequencyType\": 2, \"daysInMonthType\": 30, \"daysInYearType\": 360, "
                        + "\"isInterestRecalculationEnabled\": false, \"accountingRule\": 1, " + terms + "}"));
        final long loan = json(FeignRawHttpHelper.post("/loans",
                "{\"clientId\": " + client + ", \"productId\": " + product + ", \"loanType\": \"individual\", \"principal\": 1000, "
                        + "\"loanTermFrequency\": 4, \"loanTermFrequencyType\": 2, \"submittedOnDate\": \"2024-06-01\", "
                        + "\"expectedDisbursementDate\": \"2024-06-01\", " + terms + "}"))
                .get("loanId").getAsLong();
        FeignRawHttpHelper.post("/loans/" + loan + "?command=approve", "{\"approvedOnDate\": \"2024-06-01\", " + DATES + "}");
        FeignRawHttpHelper.post("/loans/" + loan + "?command=disburse",
                "{\"actualDisbursementDate\": \"2024-06-01\", \"transactionAmount\": 1000, " + DATES + "}");
        return loan;
    }

    private String user(final Long office, final Long staff, final String... permissions) {
        final Long role = ok(() -> fineractClient().roles().createRole(new PostRolesRequest().name(name("TILL_")).description("d")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest given = new PutRolesRoleIdPermissionsRequest();
        for (String permission : permissions) {
            given.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(role, given));
        final String username = Utils.uniqueRandomStringGenerator("till_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Till")
                        .lastname("User").email(username + "@test.example.org").officeId(office).staffId(staff).roles(List.of(role))
                        .sendPasswordToEmail(false)));
        return username;
    }

    private static long id(final String response) {
        return json(response).get("resourceId").getAsLong();
    }

    private static String name(final String prefix) {
        return Utils.uniqueRandomStringGenerator(prefix, 8);
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
