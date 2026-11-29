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
package com.micropay.fineract.savings.service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.portfolio.account.PortfolioAccountType;
import org.apache.fineract.portfolio.account.data.AccountTransferDTO;
import org.apache.fineract.portfolio.account.data.PortfolioAccountData;
import org.apache.fineract.portfolio.account.domain.AccountTransferType;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.paymentdetail.PaymentDetailConstants;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.domain.DepositAccountDomainService;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccount;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.service.DepositAccountActivationFundingService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPaymentChannelAllowListService;
import org.springframework.stereotype.Service;

/**
 * Lets the activate command of a fixed or recurring deposit say how the opening deposit is funded.
 *
 * <ul>
 * <li>{@code fundingSource} omitted: standard behaviour (linked savings account if any, otherwise a deposit with no
 * payment detail).</li>
 * <li>{@code fundingSource = TRANSFER}: an account transfer from {@code fromSavingsAccountId}, or from the linked
 * savings account when it is omitted.</li>
 * <li>{@code fundingSource = CASH}: a deposit with the given payment type and payment details, subject to the active
 * cashier rule for cash payment types.</li>
 * </ul>
 */
@Service
public class MicropayDepositAccountActivationFundingService implements DepositAccountActivationFundingService {

    public static final String FUNDING_SOURCE_PARAM = "fundingSource";
    public static final String FROM_SAVINGS_ACCOUNT_ID_PARAM = "fromSavingsAccountId";
    public static final String FUNDING_SOURCE_TRANSFER = "TRANSFER";
    public static final String FUNDING_SOURCE_CASH = "CASH";
    static final String TRANSFER_DESCRIPTION = "Term deposit funding";

    private static final Set<String> SUPPORTED_PARAMETERS = Set.of(FUNDING_SOURCE_PARAM, FROM_SAVINGS_ACCOUNT_ID_PARAM,
            PaymentDetailConstants.paymentTypeParamName, PaymentDetailConstants.accountNumberParamName,
            PaymentDetailConstants.checkNumberParamName, PaymentDetailConstants.routingCodeParamName,
            PaymentDetailConstants.receiptNumberParamName, PaymentDetailConstants.bankNumberParamName);

    private static final Set<String> PAYMENT_DETAIL_PARAMETERS = Set.of(PaymentDetailConstants.paymentTypeParamName,
            PaymentDetailConstants.accountNumberParamName, PaymentDetailConstants.checkNumberParamName,
            PaymentDetailConstants.routingCodeParamName, PaymentDetailConstants.receiptNumberParamName,
            PaymentDetailConstants.bankNumberParamName);

    private final PlatformSecurityContext context;
    private final SavingsAccountRepositoryWrapper savingsAccountRepository;
    private final AccountAssociationsReadPlatformService accountAssociationsReadPlatformService;
    private final AccountTransfersWritePlatformService accountTransfersWritePlatformService;
    private final PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    private final CashierTransactionDataValidator cashierTransactionDataValidator;
    private final DepositAccountDomainService depositAccountDomainService;
    private final SavingsAccountPaymentChannelAllowListService paymentChannelAllowListService;

    public MicropayDepositAccountActivationFundingService(final PlatformSecurityContext context,
            final SavingsAccountRepositoryWrapper savingsAccountRepository,
            final AccountAssociationsReadPlatformService accountAssociationsReadPlatformService,
            final AccountTransfersWritePlatformService accountTransfersWritePlatformService,
            final PaymentDetailWritePlatformService paymentDetailWritePlatformService,
            final CashierTransactionDataValidator cashierTransactionDataValidator,
            final DepositAccountDomainService depositAccountDomainService,
            final SavingsAccountPaymentChannelAllowListService paymentChannelAllowListService) {
        this.paymentChannelAllowListService = paymentChannelAllowListService;
        this.context = context;
        this.savingsAccountRepository = savingsAccountRepository;
        this.accountAssociationsReadPlatformService = accountAssociationsReadPlatformService;
        this.accountTransfersWritePlatformService = accountTransfersWritePlatformService;
        this.paymentDetailWritePlatformService = paymentDetailWritePlatformService;
        this.cashierTransactionDataValidator = cashierTransactionDataValidator;
        this.depositAccountDomainService = depositAccountDomainService;
    }

    @Override
    public Set<String> supportedActivationParameters() {
        return SUPPORTED_PARAMETERS;
    }

    @Override
    public boolean fundActivation(final SavingsAccount account, final Money amount, final JsonCommand command,
            final DateTimeFormatter fmt) {
        final String fundingSource = StringUtils.trimToNull(command.stringValueOfParameterNamed(FUNDING_SOURCE_PARAM));
        if (fundingSource == null) {
            rejectParametersWithoutFundingSource(account, command);
            return false;
        }
        if (FUNDING_SOURCE_TRANSFER.equalsIgnoreCase(fundingSource)) {
            fundByTransfer(account, amount, command, fmt);
            return true;
        }
        if (FUNDING_SOURCE_CASH.equalsIgnoreCase(fundingSource)) {
            fundByCash(account, amount, command, fmt);
            return true;
        }
        throw validationError(account, FUNDING_SOURCE_PARAM, "invalid",
                "fundingSource must be " + FUNDING_SOURCE_TRANSFER + " or " + FUNDING_SOURCE_CASH + ".", fundingSource);
    }

    private void rejectParametersWithoutFundingSource(final SavingsAccount account, final JsonCommand command) {
        if (command.parameterExists(FROM_SAVINGS_ACCOUNT_ID_PARAM)) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "requires.funding.source",
                    "fromSavingsAccountId needs fundingSource " + FUNDING_SOURCE_TRANSFER + ".", null);
        }
        for (final String parameter : PAYMENT_DETAIL_PARAMETERS) {
            if (command.parameterExists(parameter)) {
                throw validationError(account, parameter, "requires.funding.source",
                        parameter + " needs fundingSource " + FUNDING_SOURCE_CASH + ".", null);
            }
        }
    }

    private void fundByTransfer(final SavingsAccount account, final Money amount, final JsonCommand command, final DateTimeFormatter fmt) {
        for (final String parameter : PAYMENT_DETAIL_PARAMETERS) {
            if (command.parameterExists(parameter)) {
                throw validationError(account, parameter, "not.supported.for.transfer",
                        parameter + " is not used when the deposit is funded by transfer.", null);
            }
        }

        Long fromSavingsAccountId = command.longValueOfParameterNamed(FROM_SAVINGS_ACCOUNT_ID_PARAM);
        if (fromSavingsAccountId == null) {
            final PortfolioAccountData linked = this.accountAssociationsReadPlatformService
                    .retriveSavingsLinkedAssociation(account.getId());
            if (linked != null) {
                fromSavingsAccountId = linked.getId();
            }
        }
        if (fromSavingsAccountId == null) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "cannot.be.blank",
                    "Select the savings account to transfer the deposit from.", null);
        }

        final SavingsAccount fromSavingsAccount = this.savingsAccountRepository.findOneWithNotFoundDetection(fromSavingsAccountId);
        validateSourceAccount(account, fromSavingsAccount);

        final Locale locale = command.extractLocale();
        final boolean isRegularTransaction = false;
        final boolean isExceptionForBalanceCheck = false;
        final AccountTransferDTO transfer = new AccountTransferDTO(account.getActivationDate(), amount.getAmount(),
                PortfolioAccountType.SAVINGS, PortfolioAccountType.SAVINGS, fromSavingsAccountId, account.getId(), TRANSFER_DESCRIPTION,
                locale, fmt, null, null, null, null, null, AccountTransferType.ACCOUNT_TRANSFER.getValue(), null, null, ExternalId.empty(),
                null, account, null, isRegularTransaction, isExceptionForBalanceCheck);
        this.accountTransfersWritePlatformService.transferFunds(transfer);
    }

    private void validateSourceAccount(final SavingsAccount account, final SavingsAccount fromSavingsAccount) {
        final Long fromId = fromSavingsAccount.getId();
        if (fromSavingsAccount.depositAccountType() != DepositAccountType.SAVINGS_DEPOSIT) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "not.a.savings.account",
                    "The deposit can only be transferred from a savings account.", fromId);
        }
        if (!fromSavingsAccount.isActive()) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "not.active", "The savings account is not active.", fromId);
        }
        final boolean sameHolder = account.clientId() != null ? Objects.equals(account.clientId(), fromSavingsAccount.clientId())
                : Objects.equals(account.groupId(), fromSavingsAccount.groupId());
        if (!sameHolder) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "not.same.holder",
                    "The savings account must belong to the same customer as the deposit account.", fromId);
        }
        if (!Objects.equals(account.getCurrency().getCode(), fromSavingsAccount.getCurrency().getCode())) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "currency.mismatch",
                    "The savings account must be in the deposit account's currency.", fromId);
        }
    }

    private void fundByCash(final SavingsAccount account, final Money amount, final JsonCommand command, final DateTimeFormatter fmt) {
        if (command.parameterExists(FROM_SAVINGS_ACCOUNT_ID_PARAM)) {
            throw validationError(account, FROM_SAVINGS_ACCOUNT_ID_PARAM, "not.supported.for.cash",
                    "fromSavingsAccountId is not used when the deposit is paid in cash.", null);
        }
        if (command.longValueOfParameterNamed(PaymentDetailConstants.paymentTypeParamName) == null) {
            throw validationError(account, PaymentDetailConstants.paymentTypeParamName, "cannot.be.blank",
                    "Select the payment type for the deposit.", null);
        }

        final PaymentDetail paymentDetail = this.paymentDetailWritePlatformService.createAndPersistPaymentDetail(command, new HashMap<>());
        this.paymentChannelAllowListService.validatePaymentTypeAllowed(account, paymentDetail);
        this.cashierTransactionDataValidator.validateActiveCashierRequiredForCashTransaction(this.context.authenticatedUser(),
                paymentDetail);

        if (account instanceof FixedDepositAccount fixedDepositAccount) {
            this.depositAccountDomainService.handleFDDeposit(fixedDepositAccount, fmt, account.getActivationDate(), amount.getAmount(),
                    paymentDetail);
        } else if (account instanceof RecurringDepositAccount recurringDepositAccount) {
            final boolean isRegularTransaction = false;
            this.depositAccountDomainService.handleRDDeposit(recurringDepositAccount, fmt, account.getActivationDate(), amount.getAmount(),
                    paymentDetail, isRegularTransaction);
        } else {
            throw new IllegalArgumentException("Not a term deposit account: " + account.getId());
        }
    }

    private static PlatformApiDataValidationException validationError(final SavingsAccount account, final String parameter,
            final String code, final String message, final Object value) {
        final List<ApiParameterError> errors = new ArrayList<>();
        new DataValidatorBuilder(errors).resource(resourceName(account) + ".activation").parameter(parameter).value(value)
                .failWithCodeAndMessage(code, message);
        return new PlatformApiDataValidationException(errors);
    }

    private static String resourceName(final SavingsAccount account) {
        return account instanceof RecurringDepositAccount ? DepositAccountType.RECURRING_DEPOSIT.resourceName()
                : DepositAccountType.FIXED_DEPOSIT.resourceName();
    }
}
