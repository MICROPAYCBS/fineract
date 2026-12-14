/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.portfolio.charge.data.ChargeTierRequest;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeTier;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChargeTierRulesTest {

    private List<ApiParameterError> errors;
    private DataValidatorBuilder validator;

    @BeforeEach
    void setUp() {
        errors = new ArrayList<>();
        validator = new DataValidatorBuilder(errors).resource("charge");
    }

    private static ChargeTierRequest tier(final String from, final String to, final String amount) {
        return new ChargeTierRequest().setAmountRangeFrom(from == null ? null : new BigDecimal(from))
                .setAmountRangeTo(to == null ? null : new BigDecimal(to)).setAmount(amount == null ? null : new BigDecimal(amount));
    }

    private boolean hasError(final String code) {
        return errors.stream().anyMatch(e -> e.getUserMessageGlobalisationCode().contains(code));
    }

    @Test
    void contiguousLoanTiersPassValidation() {
        ChargeTierRules.validate(List.of(tier("0", "100000", "50"), tier("100000", null, "100")), ChargeAppliesTo.LOAN, validator);

        assertTrue(errors.isEmpty(), errors::toString);
    }

    @Test
    void savingsTiersPassValidation() {
        ChargeTierRules.validate(List.of(tier("0", "500", "5"), tier("500", null, "10")), ChargeAppliesTo.SAVINGS, validator);

        assertTrue(errors.isEmpty(), errors::toString);
    }

    @Test
    void unorderedTiersAreSortedBeforeTheContiguityCheck() {
        ChargeTierRules.validate(List.of(tier("500", null, "10"), tier("0", "500", "5")), ChargeAppliesTo.SAVINGS, validator);

        assertTrue(errors.isEmpty(), errors::toString);
    }

    @Test
    void clientChargesRejectTiers() {
        ChargeTierRules.validate(List.of(tier("0", null, "10")), ChargeAppliesTo.CLIENT, validator);

        assertTrue(hasError("not.supported.for.charge.applies.to"));
    }

    @Test
    void gapBetweenRangesFails() {
        ChargeTierRules.validate(List.of(tier("0", "100", "5"), tier("200", null, "10")), ChargeAppliesTo.LOAN, validator);

        assertTrue(hasError("must.equal.previous.to"));
    }

    @Test
    void mustStartAtZero() {
        ChargeTierRules.validate(List.of(tier("10", null, "5")), ChargeAppliesTo.LOAN, validator);

        assertTrue(hasError("must.start.at.zero"));
    }

    @Test
    void onlyLastTierMayBeOpenEnded() {
        ChargeTierRules.validate(List.of(tier("0", null, "5"), tier("100", null, "10")), ChargeAppliesTo.LOAN, validator);

        assertTrue(hasError("only.last.tier.may.be.open.ended"));
    }

    @Test
    void tierAmountMustBePositiveAndRangeToAboveFrom() {
        ChargeTierRules.validate(List.of(tier("0", "0", "0")), ChargeAppliesTo.LOAN, validator);

        assertTrue(hasError("must.be.greater.than.from"));
        assertTrue(errors.stream().anyMatch(e -> e.getParameterName().equals("chargeTiers[0].amount")), errors::toString);
    }

    @Test
    void hasTiersDetectsNonEmptyList() {
        assertTrue(ChargeTierRules.hasTiers(List.of(tier("0", null, "1"))));
        assertFalse(ChargeTierRules.hasTiers(List.of()));
        assertFalse(ChargeTierRules.hasTiers(null));
    }

    @Test
    void supportsChargeTiersAllowList() {
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.LOAN, ChargeTimeType.DISBURSEMENT));
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.LOAN, ChargeTimeType.TRANCHE_DISBURSEMENT));
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.LOAN, ChargeTimeType.SPECIFIED_DUE_DATE));
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.LOAN, ChargeTimeType.INSTALMENT_FEE));
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.LOAN, ChargeTimeType.OVERDUE_INSTALLMENT));
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.SAVINGS, ChargeTimeType.WITHDRAWAL_FEE));
        assertTrue(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.SAVINGS, ChargeTimeType.SAVINGS_NOACTIVITY_FEE));

        assertFalse(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.SAVINGS, ChargeTimeType.SAVINGS_ACTIVATION));
        assertFalse(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.SAVINGS, ChargeTimeType.ANNUAL_FEE));
        assertFalse(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.SAVINGS, ChargeTimeType.MONTHLY_FEE));
        assertFalse(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.SAVINGS, ChargeTimeType.WEEKLY_FEE));
        assertFalse(ChargeTierRules.supportsChargeTiers(ChargeAppliesTo.CLIENT, ChargeTimeType.SPECIFIED_DUE_DATE));
    }

    @Test
    void validateModeRejectsTiersWhenFlagFalse() {
        ChargeTierRules.validateMode(List.of(tier("0", null, "10")), null, null, ChargeAppliesTo.LOAN, ChargeTimeType.DISBURSEMENT, false,
                false, validator);

        assertTrue(hasError("not.allowed.when.useChargeTiers.false"));
    }

    @Test
    void validateModeRequiresTiersWhenFlagTrue() {
        ChargeTierRules.validateMode(null, null, null, ChargeAppliesTo.LOAN, ChargeTimeType.DISBURSEMENT, true, true, validator);

        assertTrue(hasError("required.when.useChargeTiers"));
    }

    @Test
    void validateModeRejectsMinCapWhenTiered() {
        ChargeTierRules.validateMode(List.of(tier("0", "100", "5"), tier("100", null, "10")), BigDecimal.ONE, null, ChargeAppliesTo.LOAN,
                ChargeTimeType.DISBURSEMENT, true, true, validator);

        assertTrue(hasError("not.supported.when.useChargeTiers"));
    }

    @Test
    void validateModeRejectsSavingsActivation() {
        ChargeTierRules.validateMode(List.of(tier("0", null, "10")), null, null, ChargeAppliesTo.SAVINGS, ChargeTimeType.SAVINGS_ACTIVATION,
                true, true, validator);

        assertTrue(hasError("not.supported.for.charge.time.type"));
    }

    @Test
    void validateModeAllowsWithdrawalFee() {
        ChargeTierRules.validateMode(List.of(tier("0", "100", "5"), tier("100", null, "10")), null, null, ChargeAppliesTo.SAVINGS,
                ChargeTimeType.WITHDRAWAL_FEE, true, true, validator);

        assertTrue(errors.isEmpty(), errors::toString);
    }

    @Test
    void toChargeTiersSortsByLowerBound() {
        final Charge charge = mock(Charge.class);

        final List<ChargeTier> tiers = ChargeTierRules.toChargeTiers(List.of(tier("100", null, "10"), tier("0", "100", "5")), charge);

        assertEquals(2, tiers.size());
        assertEquals(0, tiers.get(0).getAmountRangeFrom().compareTo(BigDecimal.ZERO));
        assertEquals(0, tiers.get(1).getAmount().compareTo(BigDecimal.TEN));
    }
}
