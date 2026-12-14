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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.portfolio.charge.data.ChargeTierRequest;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeTier;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;

/**
 * Rules for tiered charges (amount bands), on the typed charge requests.
 * <p>
 * A tiered charge takes its amount from the band the base amount falls in. Bands start at zero, follow each other with
 * no gap or overlap, and only the last may be open-ended. Tiers are only for loan and savings charges whose charge time
 * has a base amount to look up; min and max caps do not apply to them.
 */
public final class ChargeTierRules {

    public static final String CHARGE_TIERS = "chargeTiers";
    public static final String USE_CHARGE_TIERS = "useChargeTiers";
    public static final String AMOUNT_RANGE_FROM = "amountRangeFrom";
    public static final String AMOUNT_RANGE_TO = "amountRangeTo";
    public static final String AMOUNT = "amount";
    public static final String MIN_CAP = "minCap";
    public static final String MAX_CAP = "maxCap";

    private ChargeTierRules() {}

    /**
     * Charge times that already allow percentage calculation (and thus have a defined base for lookup). Flat calendar
     * fees are excluded.
     */
    public static boolean supportsChargeTiers(final ChargeAppliesTo appliesTo, final ChargeTimeType chargeTimeType) {
        if (appliesTo == null || chargeTimeType == null || chargeTimeType == ChargeTimeType.INVALID) {
            return false;
        }
        if (appliesTo.isLoanCharge()) {
            return chargeTimeType.isTimeOfDisbursement() || chargeTimeType.isTrancheDisbursement() || chargeTimeType.isOnSpecifiedDueDate()
                    || chargeTimeType.isInstalmentFee() || chargeTimeType.isOverdueInstallment();
        }
        if (appliesTo.isSavingsCharge()) {
            return chargeTimeType.isWithdrawalFee() || chargeTimeType.isSavingsNoActivityFee();
        }
        return false;
    }

    public static boolean hasTiers(final List<ChargeTierRequest> tiers) {
        return tiers != null && !tiers.isEmpty();
    }

    /**
     * Checks a request against the tier mode it ends up in.
     *
     * @param useChargeTiers
     *            the mode after the request (create: from the request; update: the request's value, else the stored
     *            one)
     * @param requireTiers
     *            when true, tiers must be sent
     * @param chargeTimeType
     *            when null, the charge-time check is skipped (the caller does it)
     */
    public static void validateMode(final List<ChargeTierRequest> tiers, final BigDecimal minCap, final BigDecimal maxCap,
            final ChargeAppliesTo appliesTo, final ChargeTimeType chargeTimeType, final boolean useChargeTiers, final boolean requireTiers,
            final DataValidatorBuilder baseDataValidator) {
        if (useChargeTiers) {
            if (appliesTo != null && !appliesTo.isLoanCharge() && !appliesTo.isSavingsCharge()) {
                baseDataValidator.reset().parameter(USE_CHARGE_TIERS).failWithCode("not.supported.for.charge.applies.to");
                return;
            }
            if (chargeTimeType != null && !supportsChargeTiers(appliesTo, chargeTimeType)) {
                baseDataValidator.reset().parameter(USE_CHARGE_TIERS).failWithCode("not.supported.for.charge.time.type");
            }
            if (minCap != null) {
                baseDataValidator.reset().parameter(MIN_CAP).failWithCode("not.supported.when.useChargeTiers");
            }
            if (maxCap != null) {
                baseDataValidator.reset().parameter(MAX_CAP).failWithCode("not.supported.when.useChargeTiers");
            }
            if (requireTiers && !hasTiers(tiers)) {
                baseDataValidator.reset().parameter(CHARGE_TIERS).failWithCode("required.when.useChargeTiers");
            } else if (hasTiers(tiers)) {
                validate(tiers, appliesTo, baseDataValidator);
            }
        } else if (hasTiers(tiers)) {
            baseDataValidator.reset().parameter(CHARGE_TIERS).failWithCode("not.allowed.when.useChargeTiers.false");
        }
    }

    /** Checks each band and that the bands start at zero and follow each other with no gap. */
    public static void validate(final List<ChargeTierRequest> tiers, final ChargeAppliesTo appliesTo,
            final DataValidatorBuilder baseDataValidator) {
        if (!hasTiers(tiers)) {
            return;
        }
        if (appliesTo == null || (!appliesTo.isLoanCharge() && !appliesTo.isSavingsCharge())) {
            baseDataValidator.reset().parameter(CHARGE_TIERS).failWithCode("not.supported.for.charge.applies.to");
            return;
        }
        for (int i = 0; i < tiers.size(); i++) {
            final ChargeTierRequest tier = tiers.get(i);
            final String prefix = CHARGE_TIERS + "[" + i + "]";
            final BigDecimal from = tier == null ? null : tier.getAmountRangeFrom();
            final BigDecimal to = tier == null ? null : tier.getAmountRangeTo();
            final BigDecimal amount = tier == null ? null : tier.getAmount();
            baseDataValidator.reset().parameter(prefix + "." + AMOUNT_RANGE_FROM).value(from).notNull().zeroOrPositiveAmount();
            baseDataValidator.reset().parameter(prefix + "." + AMOUNT).value(amount).notNull().positiveAmount();
            if (to != null) {
                baseDataValidator.reset().parameter(prefix + "." + AMOUNT_RANGE_TO).value(to).positiveAmount();
                if (from != null && to.compareTo(from) <= 0) {
                    baseDataValidator.reset().parameter(prefix + "." + AMOUNT_RANGE_TO).failWithCode("must.be.greater.than.from");
                }
            }
        }

        final List<ChargeTierRequest> sorted = new ArrayList<>(tiers.stream().filter(t -> t != null).toList());
        sorted.sort(Comparator.comparing(ChargeTierRequest::getAmountRangeFrom, Comparator.nullsFirst(Comparator.naturalOrder())));
        for (int i = 0; i < sorted.size(); i++) {
            final ChargeTierRequest current = sorted.get(i);
            if (i == 0) {
                if (current.getAmountRangeFrom() == null || current.getAmountRangeFrom().compareTo(BigDecimal.ZERO) != 0) {
                    baseDataValidator.reset().parameter(CHARGE_TIERS + "[0]." + AMOUNT_RANGE_FROM).failWithCode("must.start.at.zero");
                }
            } else {
                final ChargeTierRequest previous = sorted.get(i - 1);
                if (previous.getAmountRangeTo() == null) {
                    baseDataValidator.reset().parameter(CHARGE_TIERS + "[" + (i - 1) + "]." + AMOUNT_RANGE_TO)
                            .failWithCode("only.last.tier.may.be.open.ended");
                } else if (current.getAmountRangeFrom() == null
                        || previous.getAmountRangeTo().compareTo(current.getAmountRangeFrom()) != 0) {
                    baseDataValidator.reset().parameter(CHARGE_TIERS + "[" + i + "]." + AMOUNT_RANGE_FROM)
                            .failWithCode("must.equal.previous.to");
                }
            }
            if (i < sorted.size() - 1 && current.getAmountRangeTo() == null) {
                baseDataValidator.reset().parameter(CHARGE_TIERS + "[" + i + "]." + AMOUNT_RANGE_TO)
                        .failWithCode("only.last.tier.may.be.open.ended");
            }
        }
    }

    /** The bands as entities of the charge, lowest first. Call {@link #validate} first. */
    public static List<ChargeTier> toChargeTiers(final List<ChargeTierRequest> tiers, final Charge charge) {
        if (!hasTiers(tiers)) {
            return List.of();
        }
        final List<ChargeTier> result = new ArrayList<>();
        for (final ChargeTierRequest tier : tiers) {
            result.add(ChargeTier.create(charge, tier.getAmountRangeFrom(), tier.getAmountRangeTo(), tier.getAmount()));
        }
        result.sort(Comparator.comparing(ChargeTier::getAmountRangeFrom));
        return result;
    }
}
