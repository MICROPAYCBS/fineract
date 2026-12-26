/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.loan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.exception.InvalidCurrencyException;
import org.apache.fineract.portfolio.charge.data.ProductChargeLink;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.service.ProductChargeAmountService;
import org.apache.fineract.portfolio.charge.service.ProductChargeLinkAssembler;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketType;
import org.apache.fineract.portfolio.delinquency.exception.DelinquencyBucketNotFoundException;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRate;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRateRepositoryWrapper;
import org.apache.fineract.portfolio.fund.domain.Fund;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.exception.FundNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.LoanRepaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.service.LoanProductAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanProductUpdateUtil;
import org.apache.fineract.portfolio.loanproduct.domain.AdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationsJsonParser;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductFloatingRates;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductPaymentAllocationRule;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanSupportedFeeRefundTypes;
import org.apache.fineract.portfolio.loanproduct.domain.LoanSupportedInterestRefundTypes;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductCannotBeModifiedDueToNonClosedLoansException;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductDateException;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductNotFoundException;
import org.apache.fineract.portfolio.loanproduct.serialization.LoanProductDataValidator;
import org.apache.fineract.portfolio.rate.domain.Rate;
import org.apache.fineract.portfolio.rate.domain.RateRepositoryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Creating and changing loan products. In the JSON here ' stands for ". */
class MicropayLoanProductWritesTest {

    private static final long ID = 5L;

    private final LoanProductRepository products = mock(LoanProductRepository.class);
    private final FundRepository funds = mock(FundRepository.class);
    private final RateRepositoryWrapper rates = mock(RateRepositoryWrapper.class);
    private final FloatingRateRepositoryWrapper floatingRates = mock(FloatingRateRepositoryWrapper.class);
    private final LoanRepositoryWrapper loans = mock(LoanRepositoryWrapper.class);
    private final DelinquencyBucketRepository buckets = mock(DelinquencyBucketRepository.class);
    private final LoanRepaymentScheduleTransactionProcessorFactory processors = mock(
            LoanRepaymentScheduleTransactionProcessorFactory.class);
    private final AdvancedPaymentAllocationsJsonParser allocations = mock(AdvancedPaymentAllocationsJsonParser.class);
    private final CreditAllocationsJsonParser credits = mock(CreditAllocationsJsonParser.class);
    private final LoanProductAssembler assembler = mock(LoanProductAssembler.class);
    private final LoanProductUpdateUtil updates = mock(LoanProductUpdateUtil.class);
    private final EntityDatatableChecksWritePlatformService datatables = mock(EntityDatatableChecksWritePlatformService.class);
    private final ProductChargeLinkAssembler chargeLinks = mock(ProductChargeLinkAssembler.class);
    private final ProductChargeAmountService chargeAmounts = mock(ProductChargeAmountService.class);
    private final ProductToGLAccountMappingWritePlatformService mappings = mock(ProductToGLAccountMappingWritePlatformService.class);
    private final BusinessEventNotifierService events = mock(BusinessEventNotifierService.class);
    private final MicropayLoanProductWritePlatformServiceJpaRepositoryImpl service = new MicropayLoanProductWritePlatformServiceJpaRepositoryImpl(
            mock(PlatformSecurityContext.class), mock(LoanProductDataValidator.class), this.products, null, this.funds, this.rates,
            this.mappings, mock(FineractEntityAccessUtil.class), this.floatingRates, this.loans, this.events, this.buckets, this.processors,
            this.allocations, this.credits, this.assembler, this.updates, this.datatables, this.chargeLinks, this.chargeAmounts);
    private final LoanProduct product = mock(LoanProduct.class);
    private final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
    private final Map<String, Object> changes = new HashMap<>();

    @BeforeEach
    void setUp() {
        when(this.product.getId()).thenReturn(ID);
        when(this.product.getLoanProductRelatedDetail()).thenReturn(this.detail);
        when(this.product.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, 0));
        when(this.product.getStartDate()).thenReturn(LocalDate.of(2024, 1, 10));
        when(this.product.getPaymentAllocationRules()).thenReturn(new ArrayList<>());
        when(this.products.findById(ID)).thenReturn(Optional.of(this.product));
        when(this.updates.update(any(), any(), any(), any())).thenReturn(this.changes);
        when(this.assembler.assembleFromJson(any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(this.product);
        final LoanRepaymentScheduleTransactionProcessor processor = mock(LoanRepaymentScheduleTransactionProcessor.class);
        when(processor.getName()).thenReturn("Standard");
        when(this.processors.determineProcessor(any())).thenReturn(processor);
    }

    // ---- create

    @Test
    void aProductIsCreatedWithItsParts() {
        final FloatingRate floating = mock(FloatingRate.class);
        final Fund fund = mock(Fund.class);
        final Rate rate = mock(Rate.class);
        final DelinquencyBucket bucket = bucket(3L, DelinquencyBucketType.REGULAR);
        when(this.floatingRates.findOneWithNotFoundDetection(2L)).thenReturn(floating);
        when(this.funds.findById(1L)).thenReturn(Optional.of(fund));
        when(this.rates.findMultipleWithNotFoundDetection(List.of(4L))).thenReturn(List.of(rate));
        assertEquals(ID,
                this.service.createLoanProduct(command("{'fundId':1,'floatingRatesId':2,'delinquencyBucketId':3,'rates':[{'id':4},{}],"
                        + "'transactionProcessingStrategyCode':'s','datatables':[{'x':1}]}")).getResourceId());
        verify(this.assembler).assembleFromJson(eq(fund), eq("s"), any(), any(), any(), eq(floating), eq(List.of(rate)), any(), any());
        verify(this.product).setDelinquencyBucket(bucket);
        verify(this.product).setTransactionProcessingStrategyName("Standard");
        verify(this.datatables).saveDatatables(any(), anyString(), eq(ID), any(), any());
        verify(this.events).notifyPostBusinessEvent(any());

        this.service.createLoanProduct(command("{'startDate':'2024-01-01','closeDate':'2024-01-01'," + DATES + "}"));
        verify(this.products, org.mockito.Mockito.times(2)).saveAndFlush(this.product);
    }

    @Test
    void whatCannotBeCreated() {
        assertThrows(FundNotFoundException.class, () -> this.service.createLoanProduct(command("{'fundId':9}")));
        assertThrows(DelinquencyBucketNotFoundException.class, () -> this.service.createLoanProduct(command("{'delinquencyBucketId':9}")));
        bucket(3L, DelinquencyBucketType.WORKING_CAPITAL);
        assertThat(refused(() -> this.service.createLoanProduct(command("{'delinquencyBucketId':3}"))))
                .containsExactly("delinquencyBucketId");
        assertThrows(LoanProductDateException.class,
                () -> this.service.createLoanProduct(command("{'startDate':'2024-01-02','closeDate':'2024-01-01'," + DATES + "}")));
        final Charge downPayment = charge("USD");
        when(downPayment.isDownPaymentCharge()).thenReturn(true);
        when(this.product.getCharges()).thenReturn(List.of(downPayment));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.createLoanProduct(command("{}")));
        verify(this.products, never()).saveAndFlush(any());
        when(this.product.supportsDownPaymentCharges()).thenReturn(true);
        this.service.createLoanProduct(command("{}"));
        verify(this.products).saveAndFlush(this.product);
    }

    @Test
    void duplicatesAreNamed() {
        final Map<String, String> expected = Map.of("m_product_loan_external_id_key", "error.msg.product.loan.duplicate.externalId",
                "x 'unq_name' x", "error.msg.product.loan.duplicate.name", "m_product_loan_short_name_key",
                "error.msg.product.loan.duplicate.short.name", "Duplicate entry for short_name",
                "error.msg.product.loan.duplicate.short.name", "Duplicate entry '1-2'", "error.msg.product.loan.duplicate.charge");
        expected.forEach((database, code) -> {
            doThrow(new DataIntegrityViolationException("x", new IllegalStateException(database))).when(this.products).saveAndFlush(any());
            assertEquals(code, assertThrows(PlatformDataIntegrityException.class, () -> this.service.createLoanProduct(command("{}")))
                    .getGlobalisationMessageCode());
            this.changes.put("name", "n");
            assertEquals(code, assertThrows(PlatformDataIntegrityException.class, () -> this.service.updateLoanProduct(ID, command("{}")))
                    .getGlobalisationMessageCode());
            doThrow(new PersistenceException(new IllegalStateException(new IllegalStateException(database)))).when(this.products)
                    .saveAndFlush(any());
            assertThrows(PlatformDataIntegrityException.class, () -> this.service.createLoanProduct(command("{}")));
            assertThrows(PlatformDataIntegrityException.class, () -> this.service.updateLoanProduct(ID, command("{}")));
        });
        doThrow(new DataIntegrityViolationException("x", new IllegalStateException("other"))).when(this.products).saveAndFlush(any());
        assertThrows(RuntimeException.class, () -> this.service.createLoanProduct(command("{}")));
    }

    // ---- update

    @Test
    void nothingChangedIsNotSaved() {
        assertThat(this.service.updateLoanProduct(ID, command("{}")).getChanges()).isNullOrEmpty();
        verify(this.products, never()).saveAndFlush(any());
        assertThrows(LoanProductNotFoundException.class, () -> this.service.updateLoanProduct(6L, command("{}")));
    }

    @Test
    void fundBucketAndStrategy() {
        final Fund fund = mock(Fund.class);
        when(this.funds.findById(1L)).thenReturn(Optional.of(fund));
        final DelinquencyBucket bucket = bucket(3L, DelinquencyBucketType.REGULAR);
        this.changes.putAll(Map.of("fundId", 1L, "delinquencyBucketId", 3L, "transactionProcessingStrategyCode", "s",
                "enableIncomeCapitalization", true, "enableBuyDownFee", true));
        this.service.updateLoanProduct(ID, command("{}"));
        verify(this.product).setFund(fund);
        verify(this.product).setDelinquencyBucket(bucket);
        verify(this.product).setTransactionProcessingStrategyCode("s");
        verify(this.mappings).updateLoanProductToGLAccountMapping(eq(ID), any(), eq(false), any(), eq(true), eq(true), anyBoolean(),
                anyBoolean());
        verify(this.product).validateLoanProductPreSave();
        verify(this.products).saveAndFlush(this.product);
        this.changes.clear();
        this.changes.put("fundId", null);
        this.service.updateLoanProduct(ID, command("{}"));
        verify(this.product).setFund(null);
    }

    @Test
    void chargesFollowTheCurrency() {
        final Charge charge = charge("USD");
        final List<ProductChargeLink> links = List.of(new ProductChargeLink(charge, null));
        when(this.chargeLinks.assembleLoanProductCharges(any(), eq("USD"))).thenReturn(links);
        this.service.updateLoanProduct(ID, command("{'charges':[{'id':1}]}"));
        verify(this.product).update(List.of(charge));
        verify(this.chargeAmounts).syncLoanProductChargeAmounts(ID, links);

        when(this.product.getCharges()).thenReturn(List.of(charge));
        this.changes.put("currencyCode", "USD");
        this.service.updateLoanProduct(ID, command("{}"));
        final Charge shillings = charge("UGX");
        when(this.product.getCharges()).thenReturn(List.of(shillings));
        assertThrows(InvalidCurrencyException.class, () -> this.service.updateLoanProduct(ID, command("{}")));
    }

    @Test
    void allocationRulesAndRates() {
        this.changes.putAll(Map.of("paymentAllocation", 1, "creditAllocation", 1, "rates", 1));
        assertThat(this.service.updateLoanProduct(ID, command("{'rates':[{'id':4}]}")).getChanges()).as("the same as before")
                .isNullOrEmpty();
        this.changes.putAll(Map.of("paymentAllocation", 1, "rates", 1));
        final List<LoanProductPaymentAllocationRule> rules = List.of(mock(LoanProductPaymentAllocationRule.class));
        when(this.allocations.assembleLoanProductPaymentAllocationRules(any(), any())).thenReturn(rules);
        when(this.product.updateRates(any())).thenReturn(true);
        assertThat(this.service.updateLoanProduct(ID, command("{}")).getChanges()).containsKeys("paymentAllocation", "rates");
        verify(rules.get(0)).setLoanProduct(this.product);
    }

    @Test
    void refundTypesAndChargeOff() {
        this.service.updateLoanProduct(ID, command("{'supportedInterestRefundTypes':['MERCHANT_ISSUED_REFUND'],"
                + "'supportedFeeRefundTypes':[],'chargeOffBehaviour':'REGULAR'}"));
        verify(this.detail).setSupportedInterestRefundTypes(List.of(LoanSupportedInterestRefundTypes.MERCHANT_ISSUED_REFUND));
        verify(this.detail).setSupportedFeeRefundTypes(List.of());
        verify(this.detail).setChargeOffBehaviour(any());
        this.service.updateLoanProduct(ID,
                command("{'supportedFeeRefundTypes':['" + LoanSupportedFeeRefundTypes.values()[0].name() + "']}"));
        verify(this.detail).setSupportedFeeRefundTypes(List.of(LoanSupportedFeeRefundTypes.values()[0]));

        assertThat(refused(() -> this.service.updateLoanProduct(ID,
                command("{'supportedInterestRefundTypes':['X'],'supportedFeeRefundTypes':['X',null,{}],'rates':[1]}"))))
                .containsExactly("supportedInterestRefundTypes", "supportedFeeRefundTypes", "rates");
    }

    @Test
    void theCloseDateIsNotBeforeTheStoredStartDate() {
        assertThrows(LoanProductDateException.class,
                () -> this.service.updateLoanProduct(ID, command("{'closeDate':'2024-01-09'," + DATES + "}")));
        this.service.updateLoanProduct(ID, command("{'closeDate':'2024-01-10'," + DATES + "}"));
        this.service.updateLoanProduct(ID, command("{'closeDate':'2024-01-09','startDate':null," + DATES + "}"));
        when(this.product.getCloseDate()).thenReturn(LocalDate.of(2024, 2, 1));
        assertThrows(LoanProductDateException.class,
                () -> this.service.updateLoanProduct(ID, command("{'startDate':'2024-02-02'," + DATES + "}")));
        this.service.updateLoanProduct(ID, command("{'startDate':'2024-02-02','closeDate':null," + DATES + "}"));
    }

    @Test
    void theFloatingRateStaysWhileLoansAreOpen() {
        when(this.loans.doNonClosedLoanAccountsExistForProduct(ID)).thenReturn(true);
        assertThrows(LoanProductCannotBeModifiedDueToNonClosedLoansException.class,
                () -> this.service.updateLoanProduct(ID, command("{'isLinkedToFloatingInterestRates':true}")));
        final FloatingRate floating = mock(FloatingRate.class);
        when(floating.getId()).thenReturn(2L);
        final LoanProductFloatingRates linked = mock(LoanProductFloatingRates.class);
        when(linked.getFloatingRate()).thenReturn(floating);
        when(this.product.getFloatingRates()).thenReturn(linked);
        assertThrows(LoanProductCannotBeModifiedDueToNonClosedLoansException.class,
                () -> this.service.updateLoanProduct(ID, command("{'floatingRatesId':3}")));
        this.service.updateLoanProduct(ID, command("{'floatingRatesId':2}"));
        verify(this.floatingRates).findOneWithNotFoundDetection(2L);
    }

    @Test
    void listsMustBeLists() {
        assertThat(refused(() -> this.service.createLoanProduct(command("{'rates':null,'supportedFeeRefundTypes':'X'}"))))
                .containsExactly("supportedFeeRefundTypes", "rates");
    }

    // ---- set-up

    private static final String DATES = "'locale':'en','dateFormat':'yyyy-MM-dd'";

    private DelinquencyBucket bucket(final long id, final DelinquencyBucketType type) {
        final DelinquencyBucket bucket = mock(DelinquencyBucket.class);
        when(bucket.getBucketType()).thenReturn(type);
        when(this.buckets.findById(id)).thenReturn(Optional.of(bucket));
        return bucket;
    }

    private static Charge charge(final String currency) {
        final Charge charge = mock(Charge.class);
        when(charge.getCurrencyCode()).thenReturn(currency);
        return charge;
    }

    private static JsonCommand command(final String text) {
        final String json = text.replace('\'', '"');
        return JsonCommand.fromExistingCommand(1L, json, JsonParser.parseString(json), new FromJsonHelper(), null, null, null, null, null,
                null, null, null, null);
    }

    private static List<String> refused(final Runnable request) {
        return assertThrows(PlatformApiDataValidationException.class, request::run).getErrors().stream()
                .map(ApiParameterError::getParameterName).distinct().toList();
    }
}
