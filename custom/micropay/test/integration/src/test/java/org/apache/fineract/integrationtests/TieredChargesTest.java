/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests;

import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import com.micropay.fineract.integrationtests.MicropayFeignClientHelper;
import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.ChargeData;
import org.apache.fineract.client.models.ChargeTierData;
import org.apache.fineract.client.models.ChargeTierRequest;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoansLoanIdChargesRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsChargeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class TieredChargesTest extends FeignLoanTestBase {

    private static final int CHARGE_APPLIES_TO_LOAN = 1;
    private static final int CHARGE_APPLIES_TO_SAVINGS = 2;
    private static final int CHARGE_TIME_DISBURSEMENT = 1;
    private static final int CHARGE_TIME_WITHDRAWAL_FEE = 5;
    private static final int CHARGE_CALCULATION_FLAT = 1;
    private static final int CHARGE_PAYMENT_MODE_REGULAR = 0;
    private static final String SAVINGS_OPENED_ON = "08 January 2013";
    private static final String SAVINGS_WITHDRAWN_ON = "01 March 2013";

    private final FineractFeignClient client = FineractFeignClientHelper.getFineractFeignClient();
    private final MicropayFeignClientHelper micropayClientHelper = new MicropayFeignClientHelper(client);

    @BeforeAll
    static void ensureChargeCurrenciesSelected() {
        // Micropay only exposes charges in the tenant's selected currencies; the fixtures below use USD and EUR.
        MicropayCurrencyHelper.ensureSelected("USD", "EUR");
    }

    @Test
    public void createAndReadLoanTieredCharge() {
        final Long chargeId = chargesHelper.createCharge(loanDisbursementTieredCharge("USD")).getResourceId();
        Assertions.assertNotNull(chargeId);

        final ChargeData charge = chargesHelper.getCharge(chargeId);
        Assertions.assertEquals(Boolean.TRUE, charge.getUseChargeTiers());
        final List<ChargeTierData> tiers = charge.getChargeTiers();
        Assertions.assertNotNull(tiers);
        Assertions.assertEquals(2, tiers.size());
        Assertions.assertEquals(0, tiers.get(0).getAmountRangeFrom().compareTo(BigDecimal.ZERO));
        Assertions.assertEquals(0, tiers.get(0).getAmount().compareTo(new BigDecimal("50")));
        Assertions.assertEquals(0, tiers.get(1).getAmount().compareTo(new BigDecimal("100")));
    }

    @Test
    public void createAndReadSavingsTieredCharge() {
        final Long chargeId = chargesHelper.createCharge(savingsWithdrawalTieredCharge()).getResourceId();
        Assertions.assertNotNull(chargeId);

        final ChargeData charge = chargesHelper.getCharge(chargeId);
        Assertions.assertNotNull(charge.getChargeTiers());
        Assertions.assertEquals(2, charge.getChargeTiers().size());
    }

    @Test
    public void loanDisbursementAppliesMatchingFlatTier() {
        runAt("01 June 2024", () -> {
            final Long clientId = micropayClientHelper.createClient("01 June 2024");

            final Long chargeId = chargesHelper.createCharge(loanDisbursementTieredCharge("EUR")).getResourceId();

            // create4IProgressive() caps principal at 10000; the open-ended tier starts at 100000
            final Long loanProductId = createLoanProduct(create4IProgressive().principal(150000.0).maxPrincipal(200000.0));
            final Long loanId = applyForLoan(
                    applyLP2ProgressiveLoanRequest(clientId, loanProductId, "01 June 2024", 150000.0, 10.0, 4, null));

            // amount must be > 0 to pass validation; for tiered charges LoanChargeService resolves the real amount from
            // the tiers
            addLoanCharge(loanId,
                    new PostLoansLoanIdChargesRequest().chargeId(chargeId).amount(1.0).locale("en_GB").dateFormat("dd MMMM yyyy"));

            approveLoan(loanId, approveLoanRequest(150000.0, "01 June 2024"));
            disburseLoan(loanId, BigDecimal.valueOf(150000.0), "01 June 2024");

            final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            final Double totalFeeChargesCharged = Utils.getDoubleValue(loanDetails.getRepaymentSchedule().getTotalFeeChargesCharged());
            // base 150000 → open tier flat 100 (lookup, not progressive)
            Assertions.assertEquals(100.0, totalFeeChargesCharged, "Tiered disbursement fee should use open-ended band amount.");
        });
    }

    @Test
    public void savingsWithdrawalAppliesMatchingFlatTier() {
        final FeignSavingsHelper savingsHelper = new FeignSavingsHelper(client);
        final Long clientId = micropayClientHelper.createClient("01 January 2012");

        final Long productId = new FeignSavingsProductHelper(client)
                .createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct().minRequiredOpeningBalance(new BigDecimal("200000")))
                .getResourceId();
        final Long savingsId = savingsHelper.createApproveActivateSavings(clientId, productId, SAVINGS_OPENED_ON);
        Assertions.assertNotNull(savingsId);

        final Long chargeId = chargesHelper.createCharge(savingsWithdrawalTieredCharge()).getResourceId();
        Assertions.assertNotNull(chargeId);

        // The savings charge validator requires amount > 0 even for tiered charges; the value is a placeholder because
        // SavingsAccountCharge resolves the effective fee from the tiers at withdrawal time.
        new FeignSavingsChargeHelper(client).addChargeToSavings(savingsId, chargeId, 1.0f);

        new FeignSavingsTransactionHelper(client).withdraw(savingsId, "150000", SAVINGS_WITHDRAWN_ON);

        // Opening 200000 − withdraw 150000 − open-ended tier fee 100 = 49900
        final BigDecimal balance = savingsHelper.getSavingsSummary(savingsId).getAccountBalance();
        Assertions.assertEquals(0, new BigDecimal("49900").compareTo(balance), "Verifying balance after tiered withdrawal fee");
    }

    private static ChargeCreateRequest loanDisbursementTieredCharge(final String currencyCode) {
        return tieredCharge(CHARGE_APPLIES_TO_LOAN, CHARGE_TIME_DISBURSEMENT, currencyCode, "Charge_Loans_")
                .chargePaymentMode(CHARGE_PAYMENT_MODE_REGULAR);
    }

    private static ChargeCreateRequest savingsWithdrawalTieredCharge() {
        return tieredCharge(CHARGE_APPLIES_TO_SAVINGS, CHARGE_TIME_WITHDRAWAL_FEE, "USD", "Charge_Savings_");
    }

    /** Flat charge with lookup tiers: [0–100000 → 50], [100000–∞ → 100]. */
    private static ChargeCreateRequest tieredCharge(final int appliesTo, final int timeType, final String currencyCode,
            final String namePrefix) {
        return new ChargeCreateRequest().name(Utils.uniqueRandomStringGenerator(namePrefix, 6)).active(true).amount(0.0)
                .chargeAppliesTo(appliesTo).chargeTimeType(timeType).chargeCalculationType(CHARGE_CALCULATION_FLAT)
                .currencyCode(currencyCode).locale("en").monthDayFormat("dd MMM").useChargeTiers(true)
                .chargeTiers(List.of(
                        new ChargeTierRequest().amountRangeFrom(BigDecimal.ZERO).amountRangeTo(new BigDecimal("100000"))
                                .amount(new BigDecimal("50")),
                        new ChargeTierRequest().amountRangeFrom(new BigDecimal("100000")).amount(new BigDecimal("100"))));
    }
}
