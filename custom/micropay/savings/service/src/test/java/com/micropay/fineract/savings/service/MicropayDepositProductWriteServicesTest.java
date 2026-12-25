/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.savings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityAccessType;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.charge.service.ProductChargeAmountService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositProductDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsProductPaymentChannelLink;
import org.apache.fineract.portfolio.savings.domain.DepositProductAssembler;
import org.apache.fineract.portfolio.savings.domain.FixedDepositProduct;
import org.apache.fineract.portfolio.savings.domain.FixedDepositProductRepository;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositProduct;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositProductRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsProduct;
import org.apache.fineract.portfolio.savings.domain.SavingsProductAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsProductRepository;
import org.apache.fineract.portfolio.savings.exception.FixedDepositProductNotFoundException;
import org.apache.fineract.portfolio.savings.exception.RecurringDepositProductNotFoundException;
import org.apache.fineract.portfolio.savings.exception.SavingsProductDateException;
import org.apache.fineract.portfolio.savings.exception.SavingsProductNotFoundException;
import org.apache.fineract.portfolio.savings.service.SavingsProductPaymentChannelAssembler;
import org.apache.fineract.portfolio.savings.service.SavingsProductPaymentChannelWritePlatformService;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Creating, changing and deleting savings, fixed deposit and recurring deposit products. The three services follow the
 * same steps, so most tests run for each.
 */
class MicropayDepositProductWriteServicesTest {

    private static final Long ID = 3L;
    private static final String DATES = ", 'locale': 'en', 'dateFormat': 'yyyy-MM-dd'}";

    /** One of the three services with its product. */
    private static final class Kind {

        private final DepositAccountType type;
        private final ServiceMocks mocks;
        private final SavingsProduct product;
        private final JpaRepository<SavingsProduct, Long> repository;
        private final Class<? extends Exception> notFound;
        private Function<JsonCommand, CommandProcessingResult> create;
        private Function<JsonCommand, CommandProcessingResult> update;
        private Function<Long, CommandProcessingResult> delete;

        @SuppressWarnings("unchecked")
        Kind(final DepositAccountType type, final ServiceMocks mocks, final SavingsProduct product, final Object repository,
                final Class<? extends Exception> notFound) {
            this.type = type;
            this.mocks = mocks;
            this.product = product;
            this.repository = (JpaRepository<SavingsProduct, Long>) repository;
            this.notFound = notFound;
            when(product.getId()).thenReturn(ID);
            when(product.lockinPeriodFrequency()).thenReturn(null);
            when(product.lockinPeriodFrequencyType()).thenReturn(null);
            when(product.currency()).thenReturn(new MonetaryCurrency("UGX", 0, 0));
            when(this.repository.findById(ID)).thenReturn(Optional.of(product));
            when(mocks.get(ProductToGLAccountMappingWritePlatformService.class).updateSavingsProductToGLAccountMapping(any(), any(),
                    anyBoolean(), anyInt(), any())).thenReturn(new HashMap<>());
            changes(Map.of());
        }

        void changes(final Map<String, Object> changes) {
            when(this.product.update(any(JsonCommand.class))).thenReturn(new HashMap<>(changes));
        }

        void taxGroup(final TaxGroup taxGroup) {
            if (this.type == DepositAccountType.SAVINGS_DEPOSIT) {
                when(this.mocks.get(SavingsProductAssembler.class).assembleTaxGroup(any())).thenReturn(taxGroup);
            } else {
                when(this.mocks.get(DepositProductAssembler.class).assembleTaxGroup(any())).thenReturn(taxGroup);
            }
        }

        @Override
        public String toString() {
            return this.type.name();
        }
    }

    private static Kind savings() {
        final ServiceMocks mocks = new ServiceMocks();
        final var service = mocks.build(MicropaySavingsProductWritePlatformServiceJpaRepositoryImpl.class);
        final SavingsProduct product = mock(SavingsProduct.class);
        when(mocks.get(SavingsProductAssembler.class).assemble(any())).thenReturn(product);
        final Kind kind = new Kind(DepositAccountType.SAVINGS_DEPOSIT, mocks, product, mocks.get(SavingsProductRepository.class),
                SavingsProductNotFoundException.class);
        kind.create = service::create;
        kind.update = command -> service.update(ID, command);
        kind.delete = service::delete;
        return kind;
    }

    private static Kind fixed() {
        final ServiceMocks mocks = new ServiceMocks();
        final var service = mocks.build(MicropayFixedDepositProductWritePlatformServiceJpaRepositoryImpl.class);
        final FixedDepositProduct product = mock(FixedDepositProduct.class);
        when(mocks.get(DepositProductAssembler.class).assembleFixedDepositProduct(any())).thenReturn(product);
        final Kind kind = new Kind(DepositAccountType.FIXED_DEPOSIT, mocks, product, mocks.get(FixedDepositProductRepository.class),
                FixedDepositProductNotFoundException.class);
        kind.create = service::create;
        kind.update = command -> service.update(ID, command);
        kind.delete = service::delete;
        return kind;
    }

    private static Kind recurring() {
        final ServiceMocks mocks = new ServiceMocks();
        final var service = mocks.build(MicropayRecurringDepositProductWritePlatformServiceJpaRepositoryImpl.class);
        final RecurringDepositProduct product = mock(RecurringDepositProduct.class);
        when(mocks.get(DepositProductAssembler.class).assembleRecurringDepositProduct(any())).thenReturn(product);
        final Kind kind = new Kind(DepositAccountType.RECURRING_DEPOSIT, mocks, product, mocks.get(RecurringDepositProductRepository.class),
                RecurringDepositProductNotFoundException.class);
        kind.create = service::create;
        kind.update = command -> service.update(ID, command);
        kind.delete = service::delete;
        return kind;
    }

    static Stream<Kind> kinds() {
        return Stream.of(savings(), fixed(), recurring());
    }

    private static JsonCommand command(final String json) {
        return ServiceMocks.command(json, ID, null);
    }

    private static ProductChargeAmountService amounts(final Kind kind) {
        return kind.mocks.get(ProductChargeAmountService.class);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void aNewProductGetsItsChargesAndAccounts(final Kind kind) {
        final JsonCommand command = command("{'name': 'Gold'}");

        assertThat(kind.create.apply(command).getResourceId()).isEqualTo(ID);

        verify(kind.repository).saveAndFlush(kind.product);
        verify(amounts(kind)).syncSavingsProductChargeAmounts(ID, List.of());
        verify(kind.mocks.get(ProductToGLAccountMappingWritePlatformService.class)).createSavingProductToGLAccountMapping(ID, command,
                kind.type);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void aProductCannotCloseBeforeItStarts(final Kind kind) {
        final JsonCommand command = command("{'startDate': '2026-12-15', 'closeDate': '2026-12-14'" + DATES);

        assertThatThrownBy(() -> kind.create.apply(command)).isInstanceOf(SavingsProductDateException.class);
        assertThatThrownBy(() -> kind.update.apply(command)).isInstanceOf(SavingsProductDateException.class);

        verify(kind.repository, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void onlyAChangedProductIsSaved(final Kind kind) {
        assertThat(kind.update.apply(command("{}")).getResourceId()).isEqualTo(ID);
        verify(kind.repository, never()).saveAndFlush(any());
        verify(amounts(kind), never()).syncSavingsProductChargeAmounts(any(), any());

        kind.changes(Map.of("name", "Gold"));
        assertThat(kind.update.apply(command("{'name': 'Gold'}")).getChanges()).containsEntry("name", "Gold");
        verify(kind.repository).saveAndFlush(kind.product);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void aChargeListReplacesTheCharges(final Kind kind) {
        assertThat(kind.update.apply(command("{'charges': []}")).getChanges()).containsKey("charges");

        verify(kind.product).update(Set.of());
        verify(amounts(kind)).syncSavingsProductChargeAmounts(ID, List.of());
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void withholdingTaxNeedsATaxGroup(final Kind kind) {
        kind.changes(Map.of("taxGroupId", 5L));
        when(kind.product.withHoldTax()).thenReturn(true);
        assertThatThrownBy(() -> kind.update.apply(command("{'taxGroupId': null}"))).isInstanceOf(PlatformApiDataValidationException.class);

        final TaxGroup taxGroup = mock(TaxGroup.class);
        kind.taxGroup(taxGroup);
        when(kind.product.getTaxGroup()).thenReturn(taxGroup);
        kind.update.apply(command("{'taxGroupId': 5}"));
        verify(kind.product).setTaxGroup(taxGroup);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void aNewAccountingRuleReplacesTheAccounts(final Kind kind) {
        kind.changes(Map.of("accountingRule", 2));
        final JsonCommand command = command("{'accountingRule': 2}");

        kind.update.apply(command);

        verify(kind.mocks.get(ProductToGLAccountMappingWritePlatformService.class)).updateSavingsProductToGLAccountMapping(eq(ID),
                eq(command), eq(true), anyInt(), eq(kind.type));
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void aProductIsDeletedAndAMissingOneIsNotFound(final Kind kind) {
        assertThat(kind.delete.apply(ID).getResourceId()).isEqualTo(ID);
        verify(kind.repository).delete(kind.product);

        when(kind.repository.findById(ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> kind.delete.apply(ID)).isInstanceOf(kind.notFound);
        assertThatThrownBy(() -> kind.update.apply(command("{}"))).isInstanceOf(kind.notFound);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void aTakenNameIsNamedInTheError(final Kind kind) {
        kind.changes(Map.of("name", "Gold"));
        final JsonCommand command = command("{'name': 'Gold', 'shortName': 'GLD'}");

        for (final String constraint : List.of("sp_unq_name", "sp_unq_short_name", "some_other")) {
            final String expected = switch (constraint) {
                case "sp_unq_name" -> "name `Gold` already exists";
                case "sp_unq_short_name" -> "short name `GLD` already exists";
                default -> "Unknown data integrity issue";
            };
            when(kind.repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("violates " + constraint));
            assertThatThrownBy(() -> kind.create.apply(command)).hasStackTraceContaining(expected);
            clear(kind);
            when(kind.repository.saveAndFlush(any()))
                    .thenThrow(new PersistenceException(new IllegalStateException(new IllegalStateException("violates " + constraint))));
            assertThatThrownBy(() -> kind.update.apply(command)).hasStackTraceContaining(expected);
            clear(kind);
        }
    }

    private static void clear(final Kind kind) {
        Mockito.reset(List.of(kind.repository).toArray());
        when(kind.repository.findById(ID)).thenReturn(Optional.of(kind.product));
    }

    // ---- savings products only

    @Test
    void aSavingsProductIsLimitedToTheOfficeWhenThatIsConfigured() {
        final Kind kind = savings();

        kind.create.apply(command("{}"));

        verify(kind.mocks.get(FineractEntityAccessUtil.class))
                .checkConfigurationAndAddProductRestrictionsForUserOffice(FineractEntityAccessType.OFFICE_ACCESS_TO_SAVINGS_PRODUCTS, ID);
        verify(kind.mocks.get(SavingsProductPaymentChannelWritePlatformService.class), never()).syncProductChannels(any(), any());
    }

    @Test
    void thePaymentChannelsOfASavingsProductAreKeptWithIt() {
        final Kind kind = savings();
        final List<SavingsProductPaymentChannelLink> links = List.of();
        final JsonCommand command = command("{'paymentChannels': []}");
        when(kind.mocks.get(SavingsProductPaymentChannelAssembler.class).assemble(command, "UGX")).thenReturn(links);

        kind.create.apply(command);
        assertThat(kind.update.apply(command).getChanges()).containsKey("paymentChannels");

        verify(kind.mocks.get(SavingsProductPaymentChannelWritePlatformService.class), Mockito.times(2)).syncProductChannels(kind.product,
                links);
    }

    @Test
    void aNewCurrencyIsCheckedAgainstTheChargesTheProductHas() {
        final Kind kind = savings();
        kind.changes(Map.of("currencyCode", "UGX"));

        kind.update.apply(command("{'currencyCode': 'UGX'}"));

        verify(kind.mocks.get(SavingsProductAssembler.class)).validateChargesCurrency(any(), eq("UGX"));
    }

    @Test
    void aCloseDateSentAloneIsCheckedAgainstTheStoredStartDate() {
        final Kind kind = savings();
        when(kind.product.getStartDate()).thenReturn(LocalDate.of(2026, 12, 15));
        when(kind.product.getCloseDate()).thenReturn(LocalDate.of(2026, 12, 14));
        kind.changes(Map.of("closeDate", "2026-12-14"));

        assertThatThrownBy(() -> kind.update.apply(command("{'closeDate': '2026-12-14'" + DATES)))
                .isInstanceOf(SavingsProductDateException.class);

        kind.changes(Map.of("name", "Gold"));
        kind.update.apply(command("{'name': 'Gold'}"));
        verify(kind.repository).saveAndFlush(kind.product);
    }

    @Test
    void depositProductsCheckTheStoredDatesToo() {
        for (final Kind kind : List.of(fixed(), recurring())) {
            when(kind.product.getStartDate()).thenReturn(LocalDate.of(2026, 12, 15));

            kind.update.apply(command("{'closeDate': '2026-12-14'" + DATES));

            verify(kind.mocks.get(DepositProductDataValidator.class)).validateProductDatesForUpdate(any(), any(),
                    eq(LocalDate.of(2026, 12, 15)), any());
        }
    }
}
