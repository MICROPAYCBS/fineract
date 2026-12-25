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

import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityVisibilityService;
import org.apache.fineract.portfolio.charge.data.ChargeCreateRequest;
import org.apache.fineract.portfolio.charge.data.ChargeCreateResponse;
import org.apache.fineract.portfolio.charge.data.ChargeDeleteRequest;
import org.apache.fineract.portfolio.charge.data.ChargeDeleteResponse;
import org.apache.fineract.portfolio.charge.data.ChargeTierData;
import org.apache.fineract.portfolio.charge.data.ChargeUpdateRequest;
import org.apache.fineract.portfolio.charge.data.ChargeUpdateResponse;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeRepository;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.charge.exception.ChargeCannotBeUpdatedException;
import org.apache.fineract.portfolio.charge.exception.ChargeNotFoundException;
import org.apache.fineract.portfolio.charge.service.ChargeWriteService;
import org.apache.fineract.portfolio.charge.service.ChargeWriteServiceImpl;
import org.apache.fineract.portfolio.charge.service.LoanProductChargeUsageChecker;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeRepository;
import org.apache.fineract.portfolio.tax.domain.TaxGroupRepositoryWrapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Charge definitions with Micropay's tiered charges (amount bands).
 * <p>
 * Upstream's {@link ChargeWriteServiceImpl} does all the work on the charge itself; this service checks the tier rules
 * first ({@link ChargeTierRules}), then sets the tier mode and the bands on the saved charge. A tiered charge has no
 * min or max cap. Its amount may be zero: that rule is in upstream's request validators (ValidChargeCreate and
 * ValidChargeUpdate).
 */
@Service
public class MicropayChargeWriteServiceImpl implements ChargeWriteService {

    private static final String RESOURCE = "charge";

    private final ChargeWriteService delegate;
    private final ChargeRepository chargeRepository;

    public MicropayChargeWriteServiceImpl(final Validator validator, final ChargeRepository chargeRepository,
            final LoanProductChargeUsageChecker loanProductChargeUsageChecker,
            final FineractEntityVisibilityService fineractEntityVisibilityService, final GLAccountRepositoryWrapper glAccountRepository,
            final TaxGroupRepositoryWrapper taxGroupRepository, final PaymentTypeRepository paymentTypeRepository) {
        this.delegate = new ChargeWriteServiceImpl(validator, chargeRepository, loanProductChargeUsageChecker,
                fineractEntityVisibilityService, glAccountRepository, taxGroupRepository, paymentTypeRepository);
        this.chargeRepository = chargeRepository;
    }

    @Transactional
    @Override
    @CacheEvict(value = "charges", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('ch')")
    public ChargeCreateResponse create(final ChargeCreateRequest request) {
        final boolean useChargeTiers = Boolean.TRUE.equals(request.getUseChargeTiers());
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        ChargeTierRules.validateMode(request.getChargeTiers(), request.getMinCap(), request.getMaxCap(),
                appliesTo(request.getChargeAppliesTo()), chargeTime(request.getChargeTimeType()), useChargeTiers, true, validator);
        throwIfErrors(errors);

        final ChargeCreateResponse response = this.delegate.create(request);

        final Charge charge = findCharge(response.getResourceId());
        charge.setUseChargeTiers(useChargeTiers);
        if (useChargeTiers) {
            charge.clearMinMaxCaps();
            charge.replaceChargeTiers(ChargeTierRules.toChargeTiers(request.getChargeTiers(), charge));
        } else {
            charge.replaceChargeTiers(List.of());
        }
        this.chargeRepository.saveAndFlush(charge);
        return response;
    }

    @Transactional
    @Override
    @CacheEvict(value = "charges", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('ch')")
    public ChargeUpdateResponse update(final ChargeUpdateRequest request) {
        final Charge stored = findCharge(request.getId());
        final boolean explicitFalse = Boolean.FALSE.equals(request.getUseChargeTiers());
        final boolean treatAsTiered = Boolean.TRUE.equals(request.getUseChargeTiers())
                || (!explicitFalse && ChargeTierRules.hasTiers(request.getChargeTiers()));

        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        ChargeTierRules.validateMode(request.getChargeTiers(), treatAsTiered ? request.getMinCap() : null,
                treatAsTiered ? request.getMaxCap() : null, appliesTo(stored.getChargeAppliesTo()), null, treatAsTiered, false, validator);
        throwIfErrors(errors);

        final ChargeUpdateResponse response = this.delegate.update(request);

        final Charge charge = findCharge(request.getId());
        final Map<String, Object> changes = response.getChanges() == null ? new LinkedHashMap<>()
                : new LinkedHashMap<>(response.getChanges());
        final boolean useChargeTiers = request.getUseChargeTiers() != null ? request.getUseChargeTiers() : charge.isTiered();
        charge.setUseChargeTiers(useChargeTiers);

        if (useChargeTiers) {
            if (!charge.isLoanCharge() && !charge.isSavingsCharge()) {
                throw new ChargeCannotBeUpdatedException("error.msg.charge.tiers.not.supported",
                        "Charge tiers are only supported for loan and savings charges");
            }
            final ChargeAppliesTo appliesTo = charge.isLoanCharge() ? ChargeAppliesTo.LOAN : ChargeAppliesTo.SAVINGS;
            if (!ChargeTierRules.supportsChargeTiers(appliesTo, ChargeTimeType.fromInt(charge.getChargeTimeType()))) {
                throw new ChargeCannotBeUpdatedException("error.msg.charge.tiers.not.supported.for.charge.time.type",
                        "Charge tiers are only supported for charge time types that allow percentage calculation");
            }
            charge.clearMinMaxCaps();
            if (request.getChargeTiers() != null) {
                charge.replaceChargeTiers(ChargeTierRules.toChargeTiers(request.getChargeTiers(), charge));
                changes.put(ChargeTierRules.CHARGE_TIERS, charge.chargeTierData());
            }
            if (charge.getChargeTiers() == null || charge.getChargeTiers().isEmpty()) {
                throw new ChargeCannotBeUpdatedException("error.msg.charge.tiers.required",
                        "Charge tiers are required when useChargeTiers is true");
            }
            changes.put(ChargeTierRules.USE_CHARGE_TIERS, true);
        } else if (request.getUseChargeTiers() != null || request.getChargeTiers() != null) {
            if (charge.getAmount().signum() == 0) {
                throw new ChargeCannotBeUpdatedException("error.msg.charge.amount.required.without.tiers",
                        "Enter an amount greater than zero when a charge stops using tiers");
            }
            charge.replaceChargeTiers(List.of());
            changes.put(ChargeTierRules.USE_CHARGE_TIERS, false);
            changes.put(ChargeTierRules.CHARGE_TIERS, List.<ChargeTierData>of());
        }
        this.chargeRepository.saveAndFlush(charge);

        return ChargeUpdateResponse.builder().resourceId(response.getResourceId()).changes(changes.isEmpty() ? null : changes).build();
    }

    @Transactional
    @Override
    @CacheEvict(value = "charges", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('ch')")
    public ChargeDeleteResponse delete(final ChargeDeleteRequest request) {
        return this.delegate.delete(request);
    }

    private Charge findCharge(final Long chargeId) {
        return this.chargeRepository.findById(chargeId).orElseThrow(() -> new ChargeNotFoundException(chargeId));
    }

    private static ChargeAppliesTo appliesTo(final Integer value) {
        return value == null ? null : ChargeAppliesTo.fromInt(value);
    }

    private static ChargeTimeType chargeTime(final Integer value) {
        return value == null ? null : ChargeTimeType.fromInt(value);
    }

    private static void throwIfErrors(final List<ApiParameterError> errors) {
        if (!errors.isEmpty()) {
            throw new PlatformApiDataValidationException(errors);
        }
    }
}
