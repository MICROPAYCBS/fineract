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
package com.micropay.fineract.savings.service;

import static org.apache.fineract.portfolio.savings.SavingsApiConstants.SAVINGS_PRODUCT_RESOURCE_NAME;
import static org.apache.fineract.portfolio.savings.SavingsApiConstants.accountingRuleParamName;
import static org.apache.fineract.portfolio.savings.SavingsApiConstants.chargesParamName;
import static org.apache.fineract.portfolio.savings.SavingsApiConstants.currencyCodeParamName;
import static org.apache.fineract.portfolio.savings.SavingsApiConstants.paymentChannelsParamName;
import static org.apache.fineract.portfolio.savings.SavingsApiConstants.taxGroupIdParamName;

import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityAccessType;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.charge.data.ProductChargeLink;
import org.apache.fineract.portfolio.charge.service.ProductChargeAmountService;
import org.apache.fineract.portfolio.charge.service.ProductChargeLinkAssembler;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.apache.fineract.portfolio.savings.data.SavingsProductDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsProductPaymentChannelLink;
import org.apache.fineract.portfolio.savings.data.SavingsProductValidator;
import org.apache.fineract.portfolio.savings.domain.SavingsProduct;
import org.apache.fineract.portfolio.savings.domain.SavingsProductAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsProductRepository;
import org.apache.fineract.portfolio.savings.exception.SavingsProductDateException;
import org.apache.fineract.portfolio.savings.exception.SavingsProductNotFoundException;
import org.apache.fineract.portfolio.savings.service.SavingsProductPaymentChannelAssembler;
import org.apache.fineract.portfolio.savings.service.SavingsProductPaymentChannelWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductWritePlatformService;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class MicropaySavingsProductWritePlatformServiceJpaRepositoryImpl implements SavingsProductWritePlatformService {

    private final PlatformSecurityContext context;
    private final SavingsProductRepository savingProductRepository;
    private final SavingsProductDataValidator fromApiJsonDataValidator;
    private final SavingsProductAssembler savingsProductAssembler;
    private final ProductToGLAccountMappingWritePlatformService accountMappingWritePlatformService;
    private final FineractEntityAccessUtil fineractEntityAccessUtil;
    private final ProductChargeLinkAssembler productChargeLinkAssembler;
    private final ProductChargeAmountService productChargeAmountService;
    private final SavingsProductPaymentChannelAssembler savingsProductPaymentChannelAssembler;
    private final SavingsProductPaymentChannelWritePlatformService savingsProductPaymentChannelWritePlatformService;

    /*
     * Guaranteed to throw an exception no matter what the data integrity issue is.
     */
    private void handleDataIntegrityIssues(final JsonCommand command, final Throwable realCause, final Exception dae) {
        String msgCode = "error.msg." + SavingsApiConstants.SAVINGS_PRODUCT_RESOURCE_NAME;
        String msg = "Unknown data integrity issue with savings product.";
        String param = null;
        Object[] msgArgs = new Object[] { dae };
        final String dbMessage = databaseMessage(realCause, dae);
        if (isDuplicateName(dbMessage)) {
            final String name = command.stringValueOfParameterNamed("name");
            msgCode += ".duplicate.name";
            msg = "Savings product with name `" + name + "` already exists";
            param = "name";
            msgArgs = new Object[] { name };
        } else if (isDuplicateShortName(dbMessage)) {
            final String shortName = command.stringValueOfParameterNamed("shortName");
            msgCode += ".duplicate.short.name";
            msg = "Savings product with short name `" + shortName + "` already exists";
            param = "shortName";
            msgArgs = new Object[] { shortName };
        } else {
            msgCode += ".unknown.data.integrity.issue";
            log.error("Error occurred.", dae);
        }
        throw ErrorHandler.getMappable(dae, msgCode, msg, param, msgArgs);
    }

    private static String databaseMessage(final Throwable realCause, final Exception dae) {
        final Throwable checkEx = realCause == null ? dae : realCause;
        return checkEx.getMessage() == null ? "" : checkEx.getMessage();
    }

    private static boolean isDuplicateName(final String dbMessage) {
        return dbMessage.contains("sp_unq_name") || dbMessage.contains("m_savings_product_name_key");
    }

    private static boolean isDuplicateShortName(final String dbMessage) {
        return dbMessage.contains("sp_unq_short_name") || dbMessage.contains("m_savings_product_short_name_key");
    }

    @Transactional
    @Override
    public CommandProcessingResult create(final JsonCommand command) {

        try {
            this.fromApiJsonDataValidator.validateForCreate(command.json());
            validateInputDates(command);

            final SavingsProduct product = this.savingsProductAssembler.assemble(command);

            this.savingProductRepository.saveAndFlush(product);
            final List<ProductChargeLink> productChargeLinks = this.productChargeLinkAssembler.assembleSavingsProductCharges(command,
                    product.currency().getCode());
            this.productChargeAmountService.syncSavingsProductChargeAmounts(product.getId(), productChargeLinks);

            if (command.parameterExists(paymentChannelsParamName)) {
                final List<SavingsProductPaymentChannelLink> channelLinks = this.savingsProductPaymentChannelAssembler.assemble(command,
                        product.currency().getCode());
                this.savingsProductPaymentChannelWritePlatformService.syncProductChannels(product, channelLinks);
            }

            // save accounting mappings
            this.accountMappingWritePlatformService.createSavingProductToGLAccountMapping(product.getId(), command,
                    DepositAccountType.SAVINGS_DEPOSIT);

            // check if the office specific products are enabled. If yes, then
            // save this savings product against a specific office
            // i.e. this savings product is specific for this office.
            fineractEntityAccessUtil.checkConfigurationAndAddProductRestrictionsForUserOffice(
                    FineractEntityAccessType.OFFICE_ACCESS_TO_SAVINGS_PRODUCTS, product.getId());

            return new CommandProcessingResultBuilder() //
                    .withEntityId(product.getId()) //
                    .build();
        } catch (final DataAccessException e) {
            handleDataIntegrityIssues(command, e.getMostSpecificCause(), e);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            handleDataIntegrityIssues(command, ExceptionUtils.getRootCause(dve.getCause()), dve);
            return CommandProcessingResult.empty();
        }
    }

    @Transactional
    @Override
    public CommandProcessingResult update(final Long productId, final JsonCommand command) {

        try {
            this.context.authenticatedUser();
            final SavingsProduct product = this.savingProductRepository.findById(productId)
                    .orElseThrow(() -> new SavingsProductNotFoundException(productId));

            this.fromApiJsonDataValidator.validateForUpdate(command.json(), product);
            validateInputDates(command);

            final Map<String, Object> changes = product.update(command);
            SavingsProductValidator.validateLockinDetails(product);
            if (changes.containsKey(SavingsApiConstants.startDateParamName)
                    || changes.containsKey(SavingsApiConstants.closeDateParamName)) {
                // A request may name only one of the dates, so the date the product already has counts too
                validateDates(product.getStartDate(), product.getCloseDate());
            }

            List<ProductChargeLink> productChargeLinks = null;
            if (command.parameterExists(chargesParamName)) {
                productChargeLinks = this.productChargeLinkAssembler.assembleSavingsProductCharges(command, product.currency().getCode());
                product.update(new HashSet<>(ProductChargeLinkAssembler.toCharges(productChargeLinks)));
                changes.put(chargesParamName, command.arrayOfParameterNamed(chargesParamName));
            }

            if (changes.containsKey(currencyCodeParamName)) {
                // A request can change the currency without charges. Thus, the attached charges must also have the new
                // currency.
                this.savingsProductAssembler.validateChargesCurrency(product.charges(), product.currency().getCode());
            }

            if (changes.containsKey(taxGroupIdParamName)) {
                final TaxGroup taxGroup = this.savingsProductAssembler.assembleTaxGroup(command);
                product.setTaxGroup(taxGroup);
                if (product.withHoldTax() && product.getTaxGroup() == null) {
                    final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
                    final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                            .resource(SAVINGS_PRODUCT_RESOURCE_NAME);
                    final Long taxGroupId = null;
                    baseDataValidator.reset().parameter(taxGroupIdParamName).value(taxGroupId).notBlank();
                    throw new PlatformApiDataValidationException(dataValidationErrors);
                }
            }

            // accounting related changes
            final boolean accountingTypeChanged = changes.containsKey(accountingRuleParamName);
            final Map<String, Object> accountingMappingChanges = this.accountMappingWritePlatformService
                    .updateSavingsProductToGLAccountMapping(product.getId(), command, accountingTypeChanged, product.getAccountingType(),
                            DepositAccountType.SAVINGS_DEPOSIT);
            changes.putAll(accountingMappingChanges);

            if (!changes.isEmpty()) {
                this.savingProductRepository.saveAndFlush(product);
            }
            if (productChargeLinks != null) {
                this.productChargeAmountService.syncSavingsProductChargeAmounts(product.getId(), productChargeLinks);
            }

            if (command.parameterExists(paymentChannelsParamName)) {
                final List<SavingsProductPaymentChannelLink> channelLinks = this.savingsProductPaymentChannelAssembler.assemble(command,
                        product.currency().getCode());
                this.savingsProductPaymentChannelWritePlatformService.syncProductChannels(product, channelLinks);
                changes.put(paymentChannelsParamName, command.arrayOfParameterNamed(paymentChannelsParamName));
            }

            return new CommandProcessingResultBuilder() //
                    .withEntityId(product.getId()) //
                    .with(changes) //
                    .build();
        } catch (final DataAccessException e) {
            handleDataIntegrityIssues(command, e.getMostSpecificCause(), e);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            handleDataIntegrityIssues(command, ExceptionUtils.getRootCause(dve.getCause()), dve);
            return CommandProcessingResult.empty();
        }
    }

    @Transactional
    @Override
    public CommandProcessingResult delete(final Long productId) {

        this.context.authenticatedUser();
        final SavingsProduct product = this.savingProductRepository.findById(productId)
                .orElseThrow(() -> new SavingsProductNotFoundException(productId));

        this.savingProductRepository.delete(product);

        return new CommandProcessingResultBuilder() //
                .withEntityId(product.getId()) //
                .build();
    }

    private void validateInputDates(final JsonCommand command) {
        final LocalDate startDate = command.localDateValueOfParameterNamed(SavingsApiConstants.startDateParamName);
        final LocalDate closeDate = command.localDateValueOfParameterNamed(SavingsApiConstants.closeDateParamName);
        validateDates(startDate, closeDate);
    }

    private static void validateDates(final LocalDate startDate, final LocalDate closeDate) {
        if (closeDate != null && DateUtils.isBefore(closeDate, startDate)) {
            throw new SavingsProductDateException(startDate.toString(), closeDate.toString());
        }
    }

}
