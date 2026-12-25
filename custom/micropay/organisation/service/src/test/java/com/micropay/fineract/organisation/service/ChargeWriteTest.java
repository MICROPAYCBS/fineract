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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityVisibilityService;
import org.apache.fineract.portfolio.charge.data.ChargeCreateRequest;
import org.apache.fineract.portfolio.charge.data.ChargeDeleteRequest;
import org.apache.fineract.portfolio.charge.data.ChargeTierRequest;
import org.apache.fineract.portfolio.charge.data.ChargeUpdateRequest;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeRepository;
import org.apache.fineract.portfolio.charge.exception.ChargeCannotBeUpdatedException;
import org.apache.fineract.portfolio.charge.exception.ChargeNotFoundException;
import org.apache.fineract.portfolio.charge.service.LoanProductChargeUsageChecker;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeRepository;
import org.apache.fineract.portfolio.tax.domain.TaxGroupRepositoryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The tier rules themselves are in ChargeTierRulesTest; this is what is stored on the charge. */
class ChargeWriteTest {

    private static final int LOAN = 1;
    private static final int CLIENT = 3;
    private static final int DISBURSEMENT = 1;
    private static final int DUE_DATE = 2;

    private final ChargeRepository repository = mock(ChargeRepository.class);
    private final MicropayChargeWriteServiceImpl service = new MicropayChargeWriteServiceImpl(mock(Validator.class), this.repository,
            mock(LoanProductChargeUsageChecker.class), mock(FineractEntityVisibilityService.class), mock(GLAccountRepositoryWrapper.class),
            mock(TaxGroupRepositoryWrapper.class), mock(PaymentTypeRepository.class));
    private Charge stored;

    @BeforeEach
    void setUp() {
        when(this.repository.saveAndFlush(any())).thenAnswer(call -> {
            this.stored = call.getArgument(0);
            this.stored.setId(5L);
            return this.stored;
        });
        when(this.repository.findById(5L)).thenAnswer(call -> Optional.ofNullable(this.stored));
    }

    private static List<ChargeTierRequest> tiers(final int... amounts) {
        final java.util.ArrayList<ChargeTierRequest> tiers = new java.util.ArrayList<>();
        for (int i = 0; i < amounts.length; i++) {
            tiers.add(new ChargeTierRequest().setAmountRangeFrom(BigDecimal.valueOf(i * 1000L))
                    .setAmountRangeTo(i == amounts.length - 1 ? null : BigDecimal.valueOf((i + 1) * 1000L))
                    .setAmount(BigDecimal.valueOf(amounts[i])));
        }
        return tiers;
    }

    private void create(final int appliesTo, final double amount, final List<ChargeTierRequest> tiers) {
        final ChargeCreateRequest request = new ChargeCreateRequest();
        request.setName("Fee");
        request.setCurrencyCode("UGX");
        request.setChargeAppliesTo(appliesTo);
        request.setChargeTimeType(appliesTo == LOAN ? DISBURSEMENT : DUE_DATE);
        request.setChargeCalculationType(1);
        request.setChargePaymentMode(0);
        request.setAmount(amount);
        request.setActive(true);
        request.setLocale("en");
        if (tiers != null) {
            request.setUseChargeTiers(true);
            request.setChargeTiers(tiers);
        }
        assertThat(this.service.create(request).getResourceId()).isEqualTo(5L);
    }

    private static ChargeUpdateRequest update(final Boolean useTiers, final List<ChargeTierRequest> tiers) {
        final ChargeUpdateRequest request = new ChargeUpdateRequest();
        request.setId(5L);
        request.setLocale("en");
        request.setUseChargeTiers(useTiers);
        request.setChargeTiers(tiers);
        return request;
    }

    @Test
    void tiersAreStoredWithTheCharge() {
        create(LOAN, 0, tiers(10, 20));
        assertThat(this.stored.isTiered()).isTrue();
        assertThat(this.stored.chargeTierData()).hasSize(2);
        create(LOAN, 5, null);
        assertThat(this.stored.isTiered()).isFalse();
        assertThat(this.stored.chargeTierData()).isEmpty();
        assertThatThrownBy(() -> create(CLIENT, 5, tiers(10))).isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void tiersAreReplacedAsAWhole() {
        create(LOAN, 0, tiers(10, 20));
        assertThat(this.service.update(update(null, tiers(7))).getChanges()).containsEntry("useChargeTiers", true)
                .containsKey("chargeTiers");
        assertThat(this.stored.chargeTierData()).hasSize(1);
        assertThat(this.service.update(update(null, null)).getChanges()).containsOnlyKeys("useChargeTiers");
        assertThat(this.stored.chargeTierData()).as("not sent, so kept").hasSize(1);
    }

    @Test
    void tiersCanBeSwitchedOnLater() {
        create(LOAN, 5, null);
        assertThatThrownBy(() -> this.service.update(update(true, null))).isInstanceOf(ChargeCannotBeUpdatedException.class);
        this.stored.setUseChargeTiers(false);
        this.service.update(update(true, tiers(1, 2, 3)));
        assertThat(this.stored.isTiered()).isTrue();
        assertThat(this.stored.chargeTierData()).hasSize(3);
    }

    @Test
    void aChargeThatStopsUsingTiersNeedsAnAmount() {
        create(LOAN, 0, tiers(10));
        assertThatThrownBy(() -> this.service.update(update(false, null))).isInstanceOf(ChargeCannotBeUpdatedException.class)
                .hasMessageContaining("amount");
        final ChargeUpdateRequest withAmount = update(false, null);
        withAmount.setAmount(12.0);
        assertThat(this.service.update(withAmount).getChanges()).containsEntry("useChargeTiers", false).containsKey("amount");
        assertThat(this.stored.isTiered()).isFalse();
        assertThat(this.stored.chargeTierData()).isEmpty();
    }

    @Test
    void onlyLoanAndSavingsChargesHaveTiers() {
        create(CLIENT, 5, null);
        assertThatThrownBy(() -> this.service.update(update(true, null))).isInstanceOf(PlatformApiDataValidationException.class);
        assertThat(this.service.update(update(null, null)).getChanges()).isNull();
        create(LOAN, 5, null);
        this.stored.setChargeTimeType(6);
        assertThatThrownBy(() -> this.service.update(update(true, tiers(1)))).isInstanceOf(ChargeCannotBeUpdatedException.class);
    }

    @Test
    void anUnknownChargeIsNotFound() {
        assertThatThrownBy(() -> this.service.update(update(null, null))).isInstanceOf(ChargeNotFoundException.class);
        final ChargeDeleteRequest delete = new ChargeDeleteRequest(5L);
        assertThatThrownBy(() -> this.service.delete(delete)).isInstanceOf(ChargeNotFoundException.class);
        verify(this.repository, never()).saveAndFlush(any());
    }
}
