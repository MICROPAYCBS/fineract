/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package com.micropay.fineract.loan.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.persistence.PersistenceException;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.StatusEnum;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityAccessType;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessUtil;
import org.apache.fineract.infrastructure.event.business.domain.loan.product.LoanProductCreateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.exception.InvalidCurrencyException;
import org.apache.fineract.portfolio.charge.data.ProductChargeLink;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.service.ProductChargeAmountService;
import org.apache.fineract.portfolio.charge.service.ProductChargeLinkAssembler;
import org.apache.fineract.portfolio.delinquency.api.DelinquencyApiConstants;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketType;
import org.apache.fineract.portfolio.delinquency.exception.DelinquencyBucketNotFoundException;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRate;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRateRepositoryWrapper;
import org.apache.fineract.portfolio.fund.domain.Fund;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.exception.FundNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeOffBehaviour;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.AprCalculator;
import org.apache.fineract.portfolio.loanaccount.service.LoanProductAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanProductUpdateUtil;
import org.apache.fineract.portfolio.loanproduct.LoanProductConstants;
import org.apache.fineract.portfolio.loanproduct.domain.AdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationsJsonParser;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductCreditAllocationRule;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductPaymentAllocationRule;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanSupportedFeeRefundTypes;
import org.apache.fineract.portfolio.loanproduct.domain.LoanSupportedInterestRefundTypes;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductCannotBeModifiedDueToNonClosedLoansException;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductDateException;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductNotFoundException;
import org.apache.fineract.portfolio.loanproduct.serialization.LoanProductDataValidator;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductCreditAllocationRuleMerger;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductPaymentAllocationRuleMerger;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductWritePlatformService;
import org.apache.fineract.portfolio.rate.domain.Rate;
import org.apache.fineract.portfolio.rate.domain.RateRepositoryWrapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class MicropayLoanProductWritePlatformServiceJpaRepositoryImpl implements LoanProductWritePlatformService {

    /**
     * Settings that existing loans read from the product every time (not copied into the loan). Changing them would
     * change every existing loan at once, so they are locked once the product has loans. Policy decided 2026-10-11.
     */
    private static final List<String> LIVE_SETTINGS_LOCKED_WHEN_PRODUCT_HAS_LOANS = List.of("accountingRule", //
            LoanProductConstants.OVERDUE_DAYS_FOR_NPA_PARAMETER_NAME, //
            LoanProductConstants.ACCOUNT_MOVES_OUT_OF_NPA_ONLY_ON_ARREARS_COMPLETION_PARAM_NAME, //
            LoanProductConstants.DELINQUENCY_BUCKET_PARAM_NAME, //
            LoanProductConstants.holdGuaranteeFundsParamName, //
            LoanProductConstants.mandatoryGuaranteeParamName, //
            LoanProductConstants.minimumGuaranteeFromOwnFundsParamName, //
            LoanProductConstants.minimumGuaranteeFromGuarantorParamName, //
            LoanProductConstants.MULTI_DISBURSE_LOAN_PARAMETER_NAME, //
            LoanProductConstants.MAX_TRANCHE_COUNT_PARAMETER_NAME, //
            LoanProductConstants.DISALLOW_EXPECTED_DISBURSEMENTS, //
            LoanProductConstants.ALLOW_APPROVED_DISBURSED_AMOUNTS_OVER_APPLIED, //
            LoanProductConstants.OVER_APPLIED_CALCULATION_TYPE, //
            LoanProductConstants.OVER_APPLIED_NUMBER, //
            "syncExpectedWithDisbursementDate");

    private final PlatformSecurityContext context;
    private final LoanProductDataValidator fromApiJsonDeserializer;
    private final LoanProductRepository loanProductRepository;
    private final AprCalculator aprCalculator;
    private final FundRepository fundRepository;
    private final RateRepositoryWrapper rateRepository;
    private final ProductToGLAccountMappingWritePlatformService accountMappingWritePlatformService;
    private final FineractEntityAccessUtil fineractEntityAccessUtil;
    private final FloatingRateRepositoryWrapper floatingRateRepository;
    private final LoanRepositoryWrapper loanRepositoryWrapper;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final DelinquencyBucketRepository delinquencyBucketRepository;
    private final LoanRepaymentScheduleTransactionProcessorFactory loanRepaymentScheduleTransactionProcessorFactory;
    private final AdvancedPaymentAllocationsJsonParser advancedPaymentJsonParser;
    private final CreditAllocationsJsonParser creditAllocationsJsonParser;
    private final LoanProductAssembler loanProductAssembler;
    private final LoanProductUpdateUtil loanProductUpdateUtil;
    private final EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    private final ProductChargeLinkAssembler productChargeLinkAssembler;
    private final ProductChargeAmountService productChargeAmountService;
    private final LoanProductPaymentAllocationRuleMerger loanProductPaymentAllocationRuleMerger = new LoanProductPaymentAllocationRuleMerger();
    private final LoanProductCreditAllocationRuleMerger loanProductCreditAllocationRuleMerger = new LoanProductCreditAllocationRuleMerger();

    @Transactional
    @Override
    public CommandProcessingResult createLoanProduct(final JsonCommand command) {

        try {

            this.context.authenticatedUser();

            this.fromApiJsonDeserializer.validateForCreate(command);
            validateInputDates(command, null);
            validateListedValues(command);

            final Fund fund = findFundByIdIfProvided(command.longValueOfParameterNamed("fundId"));

            final String loanTransactionProcessingStrategyCode = command.stringValueOfParameterNamed("transactionProcessingStrategyCode");

            final String currencyCode = command.stringValueOfParameterNamed("currencyCode");
            final List<ProductChargeLink> productChargeLinks = this.productChargeLinkAssembler.assembleLoanProductCharges(command,
                    currencyCode);
            final List<Charge> charges = ProductChargeLinkAssembler.toCharges(productChargeLinks);
            final List<Rate> rates = assembleListOfProductRates(command);
            final List<LoanProductPaymentAllocationRule> loanProductPaymentAllocationRules = advancedPaymentJsonParser
                    .assembleLoanProductPaymentAllocationRules(command, loanTransactionProcessingStrategyCode);
            final List<LoanProductCreditAllocationRule> loanProductCreditAllocationRules = creditAllocationsJsonParser
                    .assembleLoanProductCreditAllocationRules(command, loanTransactionProcessingStrategyCode);
            FloatingRate floatingRate = null;
            if (command.parameterExists("floatingRatesId")) {
                floatingRate = this.floatingRateRepository
                        .findOneWithNotFoundDetection(command.longValueOfParameterNamed("floatingRatesId"));
            }
            final LoanProduct loanProduct = loanProductAssembler.assembleFromJson(fund, loanTransactionProcessingStrategyCode, charges,
                    command, this.aprCalculator, floatingRate, rates, loanProductPaymentAllocationRules, loanProductCreditAllocationRules);

            loanProduct.updateLoanProductInRelatedClasses();
            validateDownPaymentCharges(loanProduct);
            loanProduct.setTransactionProcessingStrategyName(
                    loanRepaymentScheduleTransactionProcessorFactory.determineProcessor(loanTransactionProcessingStrategyCode).getName());

            if (command.parameterExists("delinquencyBucketId")) {
                loanProduct
                        .setDelinquencyBucket(findDelinquencyBucketIdIfProvided(command.longValueOfParameterNamed("delinquencyBucketId")));
            }

            this.loanProductRepository.saveAndFlush(loanProduct);
            this.productChargeAmountService.syncLoanProductChargeAmounts(loanProduct.getId(), productChargeLinks);

            // save accounting mappings
            this.accountMappingWritePlatformService.createLoanProductToGLAccountMapping(loanProduct.getId(), command);
            this.fromApiJsonDeserializer.validateChargeAmortization(loanProduct);
            // check if the office specific products are enabled. If yes, then
            // save this savings product against a specific office
            // i.e. this savings product is specific for this office.
            fineractEntityAccessUtil.checkConfigurationAndAddProductRestrictionsForUserOffice(
                    FineractEntityAccessType.OFFICE_ACCESS_TO_LOAN_PRODUCTS, loanProduct.getId());

            if (command.parameterExists(LoanProductDataValidator.DATATABLES)) {
                this.entityDatatableChecksWritePlatformService.saveDatatables(StatusEnum.CREATE.getValue(),
                        EntityTables.LOAN_PRODUCT.getName(), loanProduct.getId(), null,
                        command.arrayOfParameterNamed(LoanProductDataValidator.DATATABLES));
            }
            this.entityDatatableChecksWritePlatformService.runTheCheck(loanProduct.getId(), EntityTables.LOAN_PRODUCT.getName(),
                    StatusEnum.CREATE.getValue(), EntityTables.LOAN_PRODUCT.getForeignKeyColumnNameOnDatatable(), null);

            businessEventNotifierService.notifyPostBusinessEvent(new LoanProductCreateBusinessEvent(loanProduct));

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(loanProduct.getId()) //
                    .build();

        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }

    }

    private Fund findFundByIdIfProvided(final Long fundId) {
        Fund fund = null;
        if (fundId != null) {
            fund = this.fundRepository.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId));
        }
        return fund;
    }

    private DelinquencyBucket findDelinquencyBucketIdIfProvided(final Long delinquencyBucketId) {
        DelinquencyBucket delinquencyBucket = null;
        if (delinquencyBucketId != null) {
            delinquencyBucket = delinquencyBucketRepository.findById(delinquencyBucketId)
                    .orElseThrow(() -> DelinquencyBucketNotFoundException.notFound(delinquencyBucketId));
            if (!DelinquencyBucketType.REGULAR.equals(delinquencyBucket.getBucketType())) {
                final String expectedType = DelinquencyBucketType.REGULAR.name();
                throw new PlatformApiDataValidationException(List.of(
                        ApiParameterError.parameterError(DelinquencyApiConstants.LOAN_PRODUCT_DELINQUENCY_BUCKET_ID_MUST_BE_OF_TYPE_CODE,
                                MessageFormat.format(DelinquencyApiConstants.DELINQUENCY_BUCKET_ID_MUST_BE_OF_TYPE_MESSAGE, expectedType),
                                LoanProductConstants.DELINQUENCY_BUCKET_PARAM_NAME, new Object[] { expectedType })));
            }
        }
        return delinquencyBucket;
    }

    @Transactional
    @Override
    public CommandProcessingResult updateLoanProduct(final Long loanProductId, final JsonCommand command) {

        try {
            this.context.authenticatedUser();

            final LoanProduct product = this.loanProductRepository.findById(loanProductId)
                    .orElseThrow(() -> new LoanProductNotFoundException(loanProductId));

            this.fromApiJsonDeserializer.validateForUpdate(command, product);
            validateInputDates(command, product);
            validateListedValues(command);

            if (anyChangeInCriticalFloatingRateLinkedParams(command, product)
                    && this.loanRepositoryWrapper.doNonClosedLoanAccountsExistForProduct(product.getId())) {
                throw new LoanProductCannotBeModifiedDueToNonClosedLoansException(product.getId());
            }

            FloatingRate floatingRate = null;
            if (command.parameterExists("floatingRatesId")) {
                floatingRate = this.floatingRateRepository
                        .findOneWithNotFoundDetection(command.longValueOfParameterNamed("floatingRatesId"));
            }

            final Map<String, Object> changes = loanProductUpdateUtil.update(product, command, this.aprCalculator, floatingRate);

            rejectLiveSettingChangesWhenProductHasLoans(product.getId(), changes);

            if (changes.containsKey("fundId")) {
                final Long fundId = (Long) changes.get("fundId");
                final Fund fund = findFundByIdIfProvided(fundId);
                product.setFund(fund);
            }

            if (changes.containsKey("delinquencyBucketId")) {
                product.setDelinquencyBucket(findDelinquencyBucketIdIfProvided((Long) changes.get("delinquencyBucketId")));
            }

            if (changes.containsKey("transactionProcessingStrategyCode")) {
                final String transactionProcessingStrategyCode = (String) changes.get("transactionProcessingStrategyCode");
                final String transactionProcessingStrategyName = loanRepaymentScheduleTransactionProcessorFactory
                        .determineProcessor(transactionProcessingStrategyCode).getName();
                product.setTransactionProcessingStrategyCode(transactionProcessingStrategyCode);
                product.setTransactionProcessingStrategyName(transactionProcessingStrategyName);
            }

            List<ProductChargeLink> productChargeLinks = null;
            if (command.parameterExists("charges")) {
                productChargeLinks = this.productChargeLinkAssembler.assembleLoanProductCharges(command, product.getCurrency().getCode());
                product.update(ProductChargeLinkAssembler.toCharges(productChargeLinks));
                changes.put("charges", command.arrayOfParameterNamed("charges"));
            }

            if (changes.containsKey("currencyCode")) {
                // A request can change the currency without charges. Thus, the attached charges must also have the new
                // currency.
                final String loanProductCurrencyCode = product.getCurrency().getCode();
                product.getCharges().forEach(charge -> validateChargeCurrency(charge, loanProductCurrencyCode));
            }

            validateDownPaymentCharges(product);

            if (changes.containsKey("paymentAllocation")) {
                final List<LoanProductPaymentAllocationRule> loanProductPaymentAllocationRules = advancedPaymentJsonParser
                        .assembleLoanProductPaymentAllocationRules(command, product.getTransactionProcessingStrategyCode());
                loanProductPaymentAllocationRules.forEach(lppar -> lppar.setLoanProduct(product));
                final boolean updated = loanProductPaymentAllocationRuleMerger.updateProductPaymentAllocationRules(product,
                        loanProductPaymentAllocationRules);
                if (!updated) {
                    changes.remove("paymentAllocation");
                }
            }

            if (changes.containsKey("creditAllocation")) {
                final List<LoanProductCreditAllocationRule> loanProductCreditAllocationRules = creditAllocationsJsonParser
                        .assembleLoanProductCreditAllocationRules(command, product.getTransactionProcessingStrategyCode());
                loanProductCreditAllocationRules.forEach(lpcar -> lpcar.setLoanProduct(product));
                final boolean updated = loanProductCreditAllocationRuleMerger.updateCreditAllocationRules(product,
                        loanProductCreditAllocationRules);
                if (!updated) {
                    changes.remove("creditAllocation");
                }
            }

            boolean enableIncomeCapitalization = product.getLoanProductRelatedDetail().isEnableIncomeCapitalization();
            if (changes.containsKey(LoanProductConstants.ENABLE_INCOME_CAPITALIZATION_PARAM_NAME)) {
                enableIncomeCapitalization = (boolean) changes.get(LoanProductConstants.ENABLE_INCOME_CAPITALIZATION_PARAM_NAME);
            }
            boolean enableBuyDownFee = product.getLoanProductRelatedDetail().isEnableBuyDownFee();
            boolean merchantBuyDownFee = product.getLoanProductRelatedDetail().isMerchantBuyDownFee();
            if (changes.containsKey(LoanProductConstants.ENABLE_BUY_DOWN_FEE_PARAM_NAME)) {
                enableBuyDownFee = (boolean) changes.get(LoanProductConstants.ENABLE_BUY_DOWN_FEE_PARAM_NAME);
            }
            final boolean enableChargeAmortization = product.getLoanProductRelatedDetail().isEnableChargeAmortization();

            // accounting related changes
            final boolean accountingTypeChanged = changes.containsKey("accountingRule");
            final Map<String, Object> accountingMappingChanges = this.accountMappingWritePlatformService
                    .updateLoanProductToGLAccountMapping(product.getId(), command, accountingTypeChanged, product.getAccountingRule(),
                            enableIncomeCapitalization, enableBuyDownFee, merchantBuyDownFee, enableChargeAmortization);
            changes.putAll(accountingMappingChanges);
            this.fromApiJsonDeserializer.validateChargeAmortization(product);

            if (changes.containsKey(LoanProductConstants.RATES_PARAM_NAME)) {
                final List<Rate> productRates = assembleListOfProductRates(command);
                final boolean updated = product.updateRates(productRates);
                if (!updated) {
                    changes.remove(LoanProductConstants.RATES_PARAM_NAME);
                }
            }

            if (command.parameterExists(LoanProductConstants.SUPPORTED_INTEREST_REFUND_TYPES)) {
                JsonArray supportedTransactionsForInterestRefund = command
                        .arrayOfParameterNamed(LoanProductConstants.SUPPORTED_INTEREST_REFUND_TYPES);
                List<LoanSupportedInterestRefundTypes> supportedInterestRefundTypes = new ArrayList<>();
                supportedTransactionsForInterestRefund.iterator().forEachRemaining(value -> {
                    supportedInterestRefundTypes.add(LoanSupportedInterestRefundTypes.valueOf(value.getAsString()));
                });
                product.getLoanProductRelatedDetail().setSupportedInterestRefundTypes(supportedInterestRefundTypes);
            }

            if (command.parameterExists(LoanProductConstants.SUPPORTED_FEE_REFUND_TYPES)) {
                final JsonArray supportedTransactionsForFeeRefund = command
                        .arrayOfParameterNamed(LoanProductConstants.SUPPORTED_FEE_REFUND_TYPES);
                final List<LoanSupportedFeeRefundTypes> supportedFeeRefundTypes = new ArrayList<>();
                supportedTransactionsForFeeRefund.iterator()
                        .forEachRemaining(value -> supportedFeeRefundTypes.add(LoanSupportedFeeRefundTypes.valueOf(value.getAsString())));
                product.getLoanProductRelatedDetail().setSupportedFeeRefundTypes(supportedFeeRefundTypes);
            }

            if (command.parameterExists(LoanProductConstants.CHARGE_OFF_BEHAVIOUR)) {
                product.getLoanProductRelatedDetail().setChargeOffBehaviour(
                        command.enumValueOfParameterNamed(LoanProductConstants.CHARGE_OFF_BEHAVIOUR, LoanChargeOffBehaviour.class));
            }

            if (!changes.isEmpty()) {
                product.validateLoanProductPreSave();
                this.loanProductRepository.saveAndFlush(product);
            }
            if (productChargeLinks != null) {
                this.productChargeAmountService.syncLoanProductChargeAmounts(product.getId(), productChargeLinks);
            }

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(loanProductId) //
                    .with(changes) //
                    .build();

        } catch (final DataIntegrityViolationException | JpaSystemException dve) {
            handleDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.resourceResult(-1L);
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }

    }

    private void rejectLiveSettingChangesWhenProductHasLoans(final Long productId, final Map<String, Object> changes) {
        final List<String> lockedChanges = LIVE_SETTINGS_LOCKED_WHEN_PRODUCT_HAS_LOANS.stream().filter(changes::containsKey).toList();
        if (lockedChanges.isEmpty() || !this.loanRepositoryWrapper.doLoansExistForProduct(productId)) {
            return;
        }
        final List<ApiParameterError> errors = new ArrayList<>();
        for (final String field : lockedChanges) {
            // 4th argument is a Long, so this binds to parameterError(code, defaultUserMessage, parameterName,
            // Object... args).
            errors.add(ApiParameterError.parameterError("validation.msg.loanproduct." + field + ".cannot.change.when.product.has.loans",
                    "`" + field + "` cannot be changed because loans already use this product. Create a new loan product instead.", field,
                    productId));
        }
        throw new PlatformApiDataValidationException("validation.msg.loanproduct.has.loans.live.settings.locked",
                "This loan product already has loans. These settings cannot be changed: " + String.join(", ", lockedChanges)
                        + ". Create a new loan product with the new settings.",
                errors);
    }

    private boolean anyChangeInCriticalFloatingRateLinkedParams(JsonCommand command, LoanProduct product) {
        final boolean isChangeFromFloatingToFlatOrViceVersa = command.isChangeInBooleanParameterNamed("isLinkedToFloatingInterestRates",
                product.isLinkedToFloatingInterestRate());
        final boolean isChangeInCriticalFloatingRateParams = product.getFloatingRates() != null
                && (command.isChangeInLongParameterNamed("floatingRatesId", product.getFloatingRates().getFloatingRate().getId())
                        || command.isChangeInBigDecimalParameterNamed("interestRateDifferential",
                                product.getFloatingRates().getInterestRateDifferential()));
        return isChangeFromFloatingToFlatOrViceVersa || isChangeInCriticalFloatingRateParams;
    }

    private void validateDownPaymentCharges(final LoanProduct product) {
        if (product.supportsDownPaymentCharges()) {
            return;
        }
        product.getCharges().stream().filter(Charge::isDownPaymentCharge).findFirst().ifPresent(charge -> {
            throw new GeneralPlatformDomainRuleException("error.msg.loan.product.down.payment.charge.requires.progressive.down.payment",
                    "Down payment charge can be attached only to a progressive loan product with down payment enabled.", charge.getId());
        });
    }

    private void validateChargeCurrency(final Charge charge, final String loanProductCurrencyCode) {
        if (!loanProductCurrencyCode.equals(charge.getCurrencyCode())) {
            final String errorMessage = "Charge and Loan Product must have the same currency.";
            throw new InvalidCurrencyException("charge", "attach.to.loan.product", errorMessage);
        }
    }

    private List<Rate> assembleListOfProductRates(final JsonCommand command) {

        final List<Rate> rates = new ArrayList<>();

        if (command.parameterExists("rates")) {
            final JsonArray ratesArray = command.arrayOfParameterNamed("rates");
            if (ratesArray != null) {
                List<Long> idList = new ArrayList<>();
                for (int i = 0; i < ratesArray.size(); i++) {

                    final JsonObject jsonObject = ratesArray.get(i).getAsJsonObject();
                    if (jsonObject.has("id")) {
                        idList.add(jsonObject.get("id").getAsLong());
                    }
                }
                rates.addAll(this.rateRepository.findMultipleWithNotFoundDetection(idList));
            }
        }

        return rates;
    }

    /*
     * Guaranteed to throw an exception no matter what the data integrity issue is.
     */
    private void handleDataIntegrityIssues(final JsonCommand command, final Throwable realCause, final Exception dve) {
        if (realCause.getMessage().contains("'external_id'") || realCause.getMessage().contains("m_product_loan_external_id_key")) {

            final String externalId = command.stringValueOfParameterNamed("externalId");
            throw new PlatformDataIntegrityException("error.msg.product.loan.duplicate.externalId",
                    "Loan Product with externalId `" + externalId + "` already exists", "externalId", externalId, realCause);
        } else if (realCause.getMessage().contains("'unq_name'") || realCause.getMessage().contains("m_product_loan_name_key")) {

            final String name = command.stringValueOfParameterNamed("name");
            throw new PlatformDataIntegrityException("error.msg.product.loan.duplicate.name",
                    "Loan product with name `" + name + "` already exists", "name", name, realCause);
        } else if (realCause.getMessage().contains("'unq_short_name'") || containsDuplicateShortnameErrorForPostgreSQL(realCause)
                || containsDuplicateShortnameErrorForMySQL(realCause)) {

            final String shortName = command.stringValueOfParameterNamed("shortName");
            throw new PlatformDataIntegrityException("error.msg.product.loan.duplicate.short.name",
                    "Loan product with short name `" + shortName + "` already exists", "shortName", shortName, realCause);
        } else if (realCause.getMessage().contains("Duplicate entry")) {
            throw new PlatformDataIntegrityException("error.msg.product.loan.duplicate.charge",
                    "Loan product may only have one charge of each type.`", "charges", realCause);
        }

        logAsErrorUnexpectedDataIntegrityException(dve);
        throw ErrorHandler.getMappable(dve, "error.msg.product.loan.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource.", null, realCause);
    }

    private static boolean containsDuplicateShortnameErrorForPostgreSQL(Throwable realCause) {
        return realCause.getMessage().contains("m_product_loan_short_name_key");
    }

    private static boolean containsDuplicateShortnameErrorForMySQL(Throwable realCause) {
        return (realCause.getMessage().contains("short_name") && realCause.getMessage().toLowerCase(Locale.ROOT).contains("duplicate"));
    }

    /** On an update, a date that is not sent keeps the stored value, so the other date is compared with that one. */
    private void validateInputDates(final JsonCommand command, final LoanProduct product) {
        final LocalDate startDate = product == null || command.parameterExists("startDate")
                ? command.localDateValueOfParameterNamed("startDate")
                : product.getStartDate();
        final LocalDate closeDate = product == null || command.parameterExists("closeDate")
                ? command.localDateValueOfParameterNamed("closeDate")
                : product.getCloseDate();

        if (closeDate != null && DateUtils.isBefore(closeDate, startDate)) {
            throw new LoanProductDateException(startDate.toString(), closeDate.toString());
        }
    }

    /** The update reads these lists without checking them, and an unknown value was a server error. */
    private void validateListedValues(final JsonCommand command) {
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("loanproduct");
        validateNames(command, LoanProductConstants.SUPPORTED_INTEREST_REFUND_TYPES, LoanSupportedInterestRefundTypes.class, validator);
        validateNames(command, LoanProductConstants.SUPPORTED_FEE_REFUND_TYPES, LoanSupportedFeeRefundTypes.class, validator);
        final JsonArray rates = arrayOrNull(command, LoanProductConstants.RATES_PARAM_NAME, validator);
        if (rates != null) {
            for (final JsonElement rate : rates) {
                if (!rate.isJsonObject()) {
                    validator.reset().parameter(LoanProductConstants.RATES_PARAM_NAME).failWithCode("must.be.objects.with.an.id");
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new PlatformApiDataValidationException(errors);
        }
    }

    private static <E extends Enum<E>> void validateNames(final JsonCommand command, final String parameter, final Class<E> names,
            final DataValidatorBuilder validator) {
        final JsonArray values = arrayOrNull(command, parameter, validator);
        if (values != null) {
            for (final JsonElement value : values) {
                validator.reset().parameter(parameter).value(value.isJsonPrimitive() ? value.getAsString() : null).notNull()
                        .isOneOfEnumValues(names);
            }
        }
    }

    private static JsonArray arrayOrNull(final JsonCommand command, final String parameter, final DataValidatorBuilder validator) {
        if (!command.parameterExists(parameter)) {
            return null;
        }
        final JsonElement value = command.parsedJson().getAsJsonObject().get(parameter);
        if (value == null || !value.isJsonArray()) {
            validator.reset().parameter(parameter).failWithCode("must.be.an.array");
            return null;
        }
        return value.getAsJsonArray();
    }

    private void logAsErrorUnexpectedDataIntegrityException(final Exception dve) {
        log.error("Error occurred.", dve);
    }
}
