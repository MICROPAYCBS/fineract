/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.accounting.service;

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.platform.configuration.MicropayGlobalConfigurationConstants;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.data.GLAccountDataForLookup;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.api.JournalEntryJsonInputParams;
import org.apache.fineract.accounting.journalentry.command.JournalEntryCommand;
import org.apache.fineract.accounting.journalentry.command.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.accounting.journalentry.data.AccountingBridgeDataDTO;
import org.apache.fineract.accounting.journalentry.data.AccountingBridgeLoanTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.AdvancedMappingtDTO;
import org.apache.fineract.accounting.journalentry.data.ChargeTaxDetailDTO;
import org.apache.fineract.accounting.journalentry.data.ClientTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.LoanChargeDTO;
import org.apache.fineract.accounting.journalentry.data.LoanChargePaidByDTO;
import org.apache.fineract.accounting.journalentry.data.LoanDTO;
import org.apache.fineract.accounting.journalentry.data.SavingsDTO;
import org.apache.fineract.accounting.journalentry.data.SharesDTO;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.exception.JournalEntriesNotFoundException;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException.GlJournalEntryInvalidReason;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryRuntimeException;
import org.apache.fineract.accounting.journalentry.serialization.JournalEntryCommandFromApiJsonDeserializer;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForLoan;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForLoanFactory;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForSavings;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForSavingsFactory;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForShares;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorForSharesFactory;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorHelper;
import org.apache.fineract.accounting.journalentry.service.CashBasedAccountingProcessorForClientTransactions;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.accounting.provisioning.domain.LoanProductProvisioningEntry;
import org.apache.fineract.accounting.provisioning.domain.ProvisioningEntry;
import org.apache.fineract.accounting.rule.domain.AccountingRule;
import org.apache.fineract.accounting.rule.domain.AccountingRuleRepository;
import org.apache.fineract.accounting.rule.exception.AccountingRuleNotFoundException;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchTransactionAccessService;
import org.apache.fineract.infrastructure.interbranch.service.InterBranchGlAccountReadService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.investor.domain.ExternalAssetOwner;
import org.apache.fineract.investor.domain.ExternalAssetOwnerRepository;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransfer;
import org.apache.fineract.investor.exception.ExternalAssetOwnerNotFoundException;
import org.apache.fineract.investor.service.AccountingService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrencyRepositoryWrapper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.PortfolioProductType;
import org.apache.fineract.portfolio.department.service.OfficeDepartmentMappingValidator;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeTaxDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanproduct.service.LoanEnumerations;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.NonTransientDataAccessException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

@RequiredArgsConstructor
@Slf4j
@Service
public class MicropayJournalEntryWritePlatformServiceJpaRepositoryImpl implements JournalEntryWritePlatformService {

    private final GLClosureRepository glClosureRepository;
    private final GLAccountRepository glAccountRepository;
    private final JournalEntryRepository glJournalEntryRepository;
    private final OfficeRepositoryWrapper officeRepositoryWrapper;
    private final AccountingProcessorForLoanFactory accountingProcessorForLoanFactory;
    private final AccountingProcessorForSavingsFactory accountingProcessorForSavingsFactory;
    private final AccountingProcessorForSharesFactory accountingProcessorForSharesFactory;
    private final AccountingProcessorHelper helper;
    private final JournalEntryCommandFromApiJsonDeserializer fromApiJsonDeserializer;
    private final FromJsonHelper fromApiJsonHelper;
    private final AccountingRuleRepository accountingRuleRepository;
    private final GLAccountReadPlatformService glAccountReadPlatformService;
    private final OrganisationCurrencyRepositoryWrapper organisationCurrencyRepository;
    private final PlatformSecurityContext context;
    private final PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    private final FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    private final CashBasedAccountingProcessorForClientTransactions accountingProcessorForClientTransactions;
    private final ConfigurationReadPlatformService configurationReadPlatformService;
    private final AccountingService accountingService;
    private final ExternalAssetOwnerRepository externalAssetOwnerRepository;
    private final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    private final LoanTransactionRepository loanTransactionRepository;
    private final OfficeDepartmentMappingValidator officeDepartmentMappingValidator;
    private final InterBranchGlAccountReadService interBranchGlAccountReadService;
    private final CrossBranchTransactionAccessService crossBranchTransactionAccessService;

    @Transactional
    @Override
    public CommandProcessingResult createJournalEntry(final JsonCommand command) {
        try {
            final JournalEntryCommand journalEntryCommand = this.fromApiJsonDeserializer.commandFromApiJson(command.json());
            journalEntryCommand.validateForCreate();

            // check office is valid
            final Long officeId = command.longValueOfParameterNamed(JournalEntryJsonInputParams.OFFICE_ID.getValue());
            final Office office = this.officeRepositoryWrapper.findOneWithNotFoundDetection(officeId);
            final Long accountRuleId = command.longValueOfParameterNamed(JournalEntryJsonInputParams.ACCOUNTING_RULE.getValue());
            final String currencyCode = command.stringValueOfParameterNamed(JournalEntryJsonInputParams.CURRENCY_CODE.getValue());

            final Map<Long, Office> entryOffices = resolveEntryOffices(journalEntryCommand, office);
            final boolean isInterBranch = entryOffices.size() > 1;
            if (isInterBranch) {
                if (accountRuleId != null) {
                    throw new GeneralPlatformDomainRuleException("error.msg.glJournalEntry.interbranch.accounting.rule.not.supported",
                            "Journal entries spanning multiple offices cannot be posted with an accounting rule.");
                }
            }
            validateJournalEntryOfficesAllowed(entryOffices.values());

            validateBusinessRulesForJournalEntries(journalEntryCommand);
            checkDebitAndCreditAccountsDiffer(journalEntryCommand.getCredits(), journalEntryCommand.getDebits(), officeId);

            /* Capture payment details */
            final Map<String, Object> changes = new LinkedHashMap<>();
            final PaymentDetail paymentDetail = this.paymentDetailWritePlatformService.createAndPersistPaymentDetail(command, changes);

            /* Set a transaction Id and save these Journal entries */
            final LocalDate transactionDate = command
                    .localDateValueOfParameterNamed(JournalEntryJsonInputParams.TRANSACTION_DATE.getValue());
            final String transactionId = generateTransactionId(officeId);
            final String referenceNumber = command.stringValueOfParameterNamed(JournalEntryJsonInputParams.REFERENCE_NUMBER.getValue());

            ExternalAssetOwner externalAssetOwner = null;
            final ExternalId externalId = ExternalIdFactory
                    .produce(command.stringValueOfParameterNamed(JournalEntryJsonInputParams.EXTERNAL_ASSET_OWNER.getValue()));
            if (!externalId.isEmpty()) {
                if (!configurationReadPlatformService
                        .retrieveGlobalConfiguration(GlobalConfigurationConstants.ASSET_EXTERNALIZATION_OF_NON_ACTIVE_LOANS).isEnabled()) {
                    throw new JournalEntryRuntimeException("error.msg.glJournalEntry.asset.externalization.not.enabled",
                            "GL Journal Entry with Asset Externalization not enabled");
                }
                final Optional<ExternalAssetOwner> optExternalAssetOwner = externalAssetOwnerRepository.findByExternalId(externalId);
                if (!optExternalAssetOwner.isPresent()) {
                    throw new ExternalAssetOwnerNotFoundException(externalId);
                }
                externalAssetOwner = optExternalAssetOwner.get();
            }

            if (accountRuleId != null) {

                final AccountingRule accountingRule = this.accountingRuleRepository.findById(accountRuleId)
                        .orElseThrow(() -> new AccountingRuleNotFoundException(accountRuleId));

                if (accountingRule.getAccountToCredit() == null) {
                    if (journalEntryCommand.getCredits() == null) {
                        throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.NO_DEBITS_OR_CREDITS, null, null, null);
                    }
                    if (journalEntryCommand.getDebits() != null) {
                        checkDebitOrCreditAccountsAreValid(accountingRule, journalEntryCommand.getCredits(),
                                journalEntryCommand.getDebits());
                        checkDebitAndCreditAmounts(journalEntryCommand.getCredits(), journalEntryCommand.getDebits());
                    }

                    saveAllDebitOrCreditEntries(journalEntryCommand, office, paymentDetail, currencyCode, transactionDate,
                            journalEntryCommand.getCredits(), transactionId, JournalEntryType.CREDIT, referenceNumber, externalAssetOwner);
                } else {
                    final GLAccount creditAccountHead = accountingRule.getAccountToCredit();
                    validateGLAccountForTransaction(creditAccountHead);
                    validateDebitOrCreditArrayForExistingGLAccount(creditAccountHead, journalEntryCommand.getCredits());
                    saveAllDebitOrCreditEntries(journalEntryCommand, office, paymentDetail, currencyCode, transactionDate,
                            journalEntryCommand.getCredits(), transactionId, JournalEntryType.CREDIT, referenceNumber, externalAssetOwner);
                }

                if (accountingRule.getAccountToDebit() == null) {
                    if (journalEntryCommand.getDebits() == null) {
                        throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.NO_DEBITS_OR_CREDITS, null, null, null);
                    }
                    if (journalEntryCommand.getCredits() != null) {
                        checkDebitOrCreditAccountsAreValid(accountingRule, journalEntryCommand.getCredits(),
                                journalEntryCommand.getDebits());
                        checkDebitAndCreditAmounts(journalEntryCommand.getCredits(), journalEntryCommand.getDebits());
                    }

                    saveAllDebitOrCreditEntries(journalEntryCommand, office, paymentDetail, currencyCode, transactionDate,
                            journalEntryCommand.getDebits(), transactionId, JournalEntryType.DEBIT, referenceNumber, externalAssetOwner);
                } else {
                    final GLAccount debitAccountHead = accountingRule.getAccountToDebit();
                    validateGLAccountForTransaction(debitAccountHead);
                    validateDebitOrCreditArrayForExistingGLAccount(debitAccountHead, journalEntryCommand.getDebits());
                    saveAllDebitOrCreditEntries(journalEntryCommand, office, paymentDetail, currencyCode, transactionDate,
                            journalEntryCommand.getDebits(), transactionId, JournalEntryType.DEBIT, referenceNumber, externalAssetOwner);
                }
            } else {

                saveAllDebitOrCreditEntries(journalEntryCommand, office, paymentDetail, currencyCode, transactionDate,
                        journalEntryCommand.getDebits(), transactionId, JournalEntryType.DEBIT, referenceNumber, externalAssetOwner);

                saveAllDebitOrCreditEntries(journalEntryCommand, office, paymentDetail, currencyCode, transactionDate,
                        journalEntryCommand.getCredits(), transactionId, JournalEntryType.CREDIT, referenceNumber, externalAssetOwner);

                if (isInterBranch) {
                    saveInterBranchClearingEntries(journalEntryCommand, office, entryOffices, currencyCode, transactionDate, transactionId,
                            referenceNumber);
                }
            }

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withOfficeId(officeId) //
                    .withTransactionId(transactionId) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            final Throwable throwable = dve.getMostSpecificCause();
            throw handleJournalEntryDataIntegrityIssues(throwable, dve);
        }
    }

    private void validateDebitOrCreditArrayForExistingGLAccount(final GLAccount glaccount,
            final SingleDebitOrCreditEntryCommand[] creditOrDebits) {
        /*
         * If a glaccount is assigned for a rule the credits or debits array should have only one entry and it must be
         * same as existing account
         */
        if (creditOrDebits.length != 1) {
            throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.INVALID_DEBIT_OR_CREDIT_ACCOUNTS, null, null, null);
        }
        for (final SingleDebitOrCreditEntryCommand creditOrDebit : creditOrDebits) {
            if (glaccount == null || creditOrDebit == null || !Objects.equals(glaccount.getId(), creditOrDebit.getGlAccountId())) {
                throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.INVALID_DEBIT_OR_CREDIT_ACCOUNTS, null, null, null);
            }
        }
    }

    @SuppressWarnings("null")
    private void checkDebitOrCreditAccountsAreValid(final AccountingRule accountingRule, final SingleDebitOrCreditEntryCommand[] credits,
            final SingleDebitOrCreditEntryCommand[] debits) {
        // Validate the debit and credit arrays are appropriate accounts
        List<GLAccountDataForLookup> allowedCreditGLAccounts;
        List<GLAccountDataForLookup> allowedDebitGLAccounts;
        int validCreditsNo = 0;
        int validDebitsNo = 0;

        if (accountingRule.getAccountToCredit() == null && credits != null && credits.length > 0) {
            allowedCreditGLAccounts = this.glAccountReadPlatformService.retrieveAccountsByTagId(accountingRule.getId(),
                    JournalEntryType.CREDIT.getValue());
            for (final GLAccountDataForLookup accountDataForLookup : allowedCreditGLAccounts) {
                for (final SingleDebitOrCreditEntryCommand credit : credits) {
                    if (credit.getGlAccountId().equals(accountDataForLookup.getId())) {
                        validCreditsNo++;
                    }
                }
            }
            if (credits.length != validCreditsNo) {
                throw new JournalEntryRuntimeException("error.msg.glJournalEntry.invalid.credits", "Invalid Credits.");
            }
        }

        if (accountingRule.getAccountToDebit() == null && debits != null && debits.length > 0) {
            allowedDebitGLAccounts = this.glAccountReadPlatformService.retrieveAccountsByTagId(accountingRule.getId(),
                    JournalEntryType.DEBIT.getValue());
            for (final GLAccountDataForLookup accountDataForLookup : allowedDebitGLAccounts) {
                for (final SingleDebitOrCreditEntryCommand debit : debits) {
                    if (debit.getGlAccountId().equals(accountDataForLookup.getId())) {
                        validDebitsNo++;
                    }
                }
            }
            if (debits.length != validDebitsNo) {
                throw new JournalEntryRuntimeException("error.msg.glJournalEntry.invalid.debits", "Invalid Debits");
            }
        }
    }

    private void checkDebitAndCreditAmounts(final SingleDebitOrCreditEntryCommand[] credits,
            final SingleDebitOrCreditEntryCommand[] debits) {
        // sum of all debits must be = sum of all credits
        BigDecimal creditsSum = BigDecimal.ZERO;
        BigDecimal debitsSum = BigDecimal.ZERO;
        for (final SingleDebitOrCreditEntryCommand creditEntryCommand : credits) {
            if (creditEntryCommand.getAmount() == null || creditEntryCommand.getGlAccountId() == null) {
                throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.DEBIT_CREDIT_ACCOUNT_OR_AMOUNT_EMPTY, null, null, null);
            }
            creditsSum = creditsSum.add(creditEntryCommand.getAmount());
        }
        for (final SingleDebitOrCreditEntryCommand debitEntryCommand : debits) {
            if (debitEntryCommand.getAmount() == null || debitEntryCommand.getGlAccountId() == null) {
                throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.DEBIT_CREDIT_ACCOUNT_OR_AMOUNT_EMPTY, null, null, null);
            }
            debitsSum = debitsSum.add(debitEntryCommand.getAmount());
        }
        if (creditsSum.compareTo(debitsSum) != 0) {
            throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.DEBIT_CREDIT_SUM_MISMATCH, null, null, null);
        }
    }

    // Upstream (FINERACT-3300 era) rejects a manual entry that debits and credits the same GL account. Micropay: an
    // inter-branch entry may use one GL account in two offices, so only the same account in the same office is
    // rejected.
    private void checkDebitAndCreditAccountsDiffer(final SingleDebitOrCreditEntryCommand[] credits,
            final SingleDebitOrCreditEntryCommand[] debits, final Long headerOfficeId) {
        for (final SingleDebitOrCreditEntryCommand credit : credits) {
            for (final SingleDebitOrCreditEntryCommand debit : debits) {
                if (Objects.equals(credit.getGlAccountId(), debit.getGlAccountId())
                        && Objects.equals(lineOfficeId(credit, headerOfficeId), lineOfficeId(debit, headerOfficeId))) {
                    throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.DEBIT_CREDIT_SAME_ACCOUNT, null, null, null);
                }
            }
        }
    }

    private static Long lineOfficeId(final SingleDebitOrCreditEntryCommand line, final Long headerOfficeId) {
        return line.getOfficeId() != null ? line.getOfficeId() : headerOfficeId;
    }

    private void validateGLAccountForTransaction(final GLAccount creditOrDebitAccountHead) {
        /*
         * validate that the account allows manual adjustments and is not disabled
         **/
        if (creditOrDebitAccountHead.isDisabled()) {
            throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.GL_ACCOUNT_DISABLED, null,
                    creditOrDebitAccountHead.getName(), creditOrDebitAccountHead.getGlCode());
        } else if (!creditOrDebitAccountHead.isManualEntriesAllowed()) {
            throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.GL_ACCOUNT_MANUAL_ENTRIES_NOT_PERMITTED, null,
                    creditOrDebitAccountHead.getName(), creditOrDebitAccountHead.getGlCode());
        }
    }

    @Transactional
    @Override
    public CommandProcessingResult revertJournalEntry(final JsonCommand command) {
        // is the transaction Id valid
        final List<JournalEntry> journalEntries = this.glJournalEntryRepository
                .findUnReversedManualJournalEntriesByTransactionId(command.getTransactionId());
        String reversalComment = command.stringValueOfParameterNamed("comments");

        if (journalEntries.size() <= 1) {
            throw new JournalEntriesNotFoundException(command.getTransactionId());
        }
        validateOfficesOfEntriesAllowed(journalEntries);
        final String reversalTransactionId = revertJournalEntry(journalEntries, reversalComment);
        return new CommandProcessingResultBuilder() //
                .withTransactionId(reversalTransactionId) //
                .build();
    }

    private static final String PARAM_TRANSACTION_COMMENTS = "transactionComments";
    private static final String PARAM_ENTRIES = "entries";

    @Transactional
    @Override
    public CommandProcessingResult updateJournalEntryNarration(final JsonCommand command) {
        final String transactionId = command.getTransactionId();
        final String transactionComments = validateAndExtractTransactionComments(command.json());

        final List<JournalEntry> journalEntries = this.glJournalEntryRepository
                .findUnReversedManualJournalEntriesByTransactionId(transactionId);
        if (journalEntries == null || journalEntries.isEmpty()) {
            throw new JournalEntriesNotFoundException(transactionId);
        }
        validateOfficesOfEntriesAllowed(journalEntries);

        for (final JournalEntry journalEntry : journalEntries) {
            journalEntry.updateTransactionComment(transactionComments);
            this.helper.persistJournalEntry(journalEntry);
        }

        return new CommandProcessingResultBuilder() //
                .withTransactionId(transactionId) //
                .build();
    }

    @Transactional
    @Override
    public CommandProcessingResult updateJournalEntryLineNarration(final JsonCommand command) {
        final Long journalEntryId = command.entityId();
        final String comments = validateAndExtractLineComments(command.json());

        final JournalEntry journalEntry = this.glJournalEntryRepository.findById(journalEntryId)
                .orElseThrow(() -> new JournalEntriesNotFoundException(journalEntryId));
        validateManualUnreversedLine(journalEntry, journalEntryId);
        validateOfficesOfEntriesAllowed(List.of(journalEntry));

        journalEntry.updateDescription(comments);
        this.helper.persistJournalEntry(journalEntry);

        return new CommandProcessingResultBuilder() //
                .withEntityId(journalEntryId) //
                .withTransactionId(journalEntry.getTransactionId()) //
                .build();
    }

    @Transactional
    @Override
    public CommandProcessingResult updateJournalEntryLineNarrations(final JsonCommand command) {
        final String transactionId = command.getTransactionId();
        final List<JournalEntry> manualEntries = this.glJournalEntryRepository
                .findUnReversedManualJournalEntriesByTransactionId(transactionId);
        if (manualEntries == null || manualEntries.isEmpty()) {
            throw new JournalEntriesNotFoundException(transactionId);
        }
        validateOfficesOfEntriesAllowed(manualEntries);

        final Map<Long, JournalEntry> byId = new HashMap<>();
        for (final JournalEntry entry : manualEntries) {
            byId.put(entry.getId(), entry);
        }

        final JsonElement element = this.fromApiJsonHelper.parse(command.json());
        validateLineNarrationsPayload(command.json(), element);

        final com.google.gson.JsonArray entriesArray = element.getAsJsonObject().getAsJsonArray(PARAM_ENTRIES);
        for (final JsonElement entryElement : entriesArray) {
            final JsonElement idElement = entryElement.getAsJsonObject().get("id");
            final Long lineId = idElement == null || idElement.isJsonNull() ? null : idElement.getAsLong();
            final String comments = this.fromApiJsonHelper.extractStringNamed(JournalEntryJsonInputParams.COMMENTS.getValue(),
                    entryElement);

            final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
            final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLJournalEntry");
            baseDataValidator.reset().parameter("id").value(lineId).notNull().integerGreaterThanZero();
            baseDataValidator.reset().parameter(JournalEntryJsonInputParams.COMMENTS.getValue()).value(comments).notNull()
                    .notExceedingLengthOf(500);
            if (!dataValidationErrors.isEmpty()) {
                throw new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.",
                        dataValidationErrors);
            }

            final JournalEntry journalEntry = byId.get(lineId);
            if (journalEntry == null) {
                throw new JournalEntriesNotFoundException(transactionId + ":" + lineId);
            }
            journalEntry.updateDescription(comments);
            this.helper.persistJournalEntry(journalEntry);
        }

        return new CommandProcessingResultBuilder() //
                .withTransactionId(transactionId) //
                .build();
    }

    private void validateManualUnreversedLine(final JournalEntry journalEntry, final Long journalEntryId) {
        if (!journalEntry.isManualEntry() || journalEntry.isReversed()) {
            throw new JournalEntriesNotFoundException(journalEntryId);
        }
    }

    private String validateAndExtractTransactionComments(final String json) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        final Set<String> supportedParameters = new HashSet<>();
        supportedParameters.add(PARAM_TRANSACTION_COMMENTS);
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, supportedParameters);

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final String transactionComments = this.fromApiJsonHelper.extractStringNamed(PARAM_TRANSACTION_COMMENTS, element);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLJournalEntry");
        baseDataValidator.reset().parameter(PARAM_TRANSACTION_COMMENTS).value(transactionComments).notNull().notExceedingLengthOf(500);
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.",
                    dataValidationErrors);
        }
        return transactionComments;
    }

    private String validateAndExtractLineComments(final String json) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        final Set<String> supportedParameters = new HashSet<>();
        supportedParameters.add(JournalEntryJsonInputParams.COMMENTS.getValue());
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, supportedParameters);

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final String comments = this.fromApiJsonHelper.extractStringNamed(JournalEntryJsonInputParams.COMMENTS.getValue(), element);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLJournalEntry");
        baseDataValidator.reset().parameter(JournalEntryJsonInputParams.COMMENTS.getValue()).value(comments).notNull()
                .notExceedingLengthOf(500);
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.",
                    dataValidationErrors);
        }
        return comments;
    }

    private void validateLineNarrationsPayload(final String json, final JsonElement element) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        final Set<String> supportedParameters = new HashSet<>();
        supportedParameters.add(PARAM_ENTRIES);
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, supportedParameters);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLJournalEntry");
        if (element == null || !element.isJsonObject() || !element.getAsJsonObject().has(PARAM_ENTRIES)
                || !element.getAsJsonObject().get(PARAM_ENTRIES).isJsonArray()
                || element.getAsJsonObject().getAsJsonArray(PARAM_ENTRIES).isEmpty()) {
            baseDataValidator.reset().parameter(PARAM_ENTRIES).failWithCode("must.not.be.empty");
        }
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.",
                    dataValidationErrors);
        }
    }

    @Override
    public void createJournalEntryForReversedLoanTransaction(final LocalDate transactionDate, final String loanTransactionId,
            final Long officeId) {
        final GLClosure latestGLClosure = this.helper.getLatestClosureByBranch(officeId);
        this.helper.checkForBranchClosures(latestGLClosure, transactionDate);
        final String transactionId = AccountingProcessorHelper.LOAN_TRANSACTION_IDENTIFIER + loanTransactionId;
        final List<JournalEntry> journalEntries = this.glJournalEntryRepository.findJournalEntries(transactionId,
                PortfolioProductType.LOAN.getValue());
        if (journalEntries == null || journalEntries.isEmpty()) {
            return;
        }
        for (final JournalEntry journalEntry : journalEntries) {
            final JournalEntry reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                    journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), transactionId, false, transactionDate,
                    journalEntry.isDebitEntry() ? JournalEntryType.CREDIT : JournalEntryType.DEBIT, journalEntry.getAmount(),
                    journalEntry.getDescription(), journalEntry.getEntityType(), journalEntry.getEntityId(),
                    journalEntry.getReferenceNumber(), journalEntry.getLoanTransactionId(), journalEntry.getSavingsTransactionId(),
                    journalEntry.getClientTransactionId(), journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
            helper.persistJournalEntry(reversalJournalEntry);
        }
    }

    public String revertJournalEntry(final List<JournalEntry> journalEntries, String reversalComment) {
        final Long officeId = journalEntries.get(0).getOffice().getId();
        final String reversalTransactionId = generateTransactionId(officeId);
        final boolean manualEntry = true;

        final boolean useDefaultComment = StringUtils.isBlank(reversalComment);

        validateCommentForReversal(reversalComment);

        // Before reversal validate accounting closure is done for every branch involved in the transaction
        // (inter-branch transactions carry entries in more than one office).
        final LocalDate journalEntriesTransactionDate = journalEntries.get(0).getTransactionDate();
        final Set<Long> entryOfficeIds = new LinkedHashSet<>();
        for (final JournalEntry journalEntry : journalEntries) {
            entryOfficeIds.add(journalEntry.getOffice().getId());
        }
        for (final Long entryOfficeId : entryOfficeIds) {
            final GLClosure latestGLClosureByBranch = this.glClosureRepository.getLatestGLClosureByBranch(entryOfficeId);
            if (latestGLClosureByBranch != null) {
                if (!DateUtils.isBefore(latestGLClosureByBranch.getClosingDate(), journalEntriesTransactionDate)) {
                    final String accountName = null;
                    final String accountGLCode = null;
                    throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.ACCOUNTING_CLOSED,
                            latestGLClosureByBranch.getClosingDate(), accountName, accountGLCode);
                }
            }
        }

        for (final JournalEntry journalEntry : journalEntries) {
            JournalEntry reversalJournalEntry;
            if (useDefaultComment) {
                reversalComment = "Reversal entry for Journal Entry with Entry Id  :" + journalEntry.getId() + " and transaction Id "
                        + journalEntry.getTransactionId();
            }
            if (journalEntry.isDebitEntry()) {
                reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                        journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), reversalTransactionId, manualEntry,
                        journalEntry.getTransactionDate(), JournalEntryType.CREDIT, journalEntry.getAmount(), reversalComment, null, null,
                        journalEntry.getReferenceNumber(), journalEntry.getLoanTransactionId(), journalEntry.getSavingsTransactionId(),
                        journalEntry.getClientTransactionId(), journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
            } else {
                reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                        journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), reversalTransactionId, manualEntry,
                        journalEntry.getTransactionDate(), JournalEntryType.DEBIT, journalEntry.getAmount(), reversalComment, null, null,
                        journalEntry.getReferenceNumber(), journalEntry.getLoanTransactionId(), journalEntry.getSavingsTransactionId(),
                        journalEntry.getClientTransactionId(), journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
            }
            // save the reversal entry
            helper.persistJournalEntry(reversalJournalEntry);
            journalEntry.setReversed(true);
            journalEntry.setReversalJournalEntry(reversalJournalEntry);
            // save the updated journal entry
            helper.persistJournalEntry(journalEntry);
        }
        return reversalTransactionId;
    }

    public String revertProvisioningJournalEntries(final LocalDate reversalTransactionDate, final Long entityId, final Integer entityType) {
        List<JournalEntry> journalEntries = this.glJournalEntryRepository.findProvisioningJournalEntriesByEntityId(entityId, entityType);
        final String reversalTransactionId = journalEntries.get(0).getTransactionId();
        for (final JournalEntry journalEntry : journalEntries) {
            JournalEntry reversalJournalEntry;
            String reversalComment = "Reversal entry for Journal Entry with Entry Id  :" + journalEntry.getId() + " and transaction Id "
                    + journalEntry.getTransactionId();
            if (journalEntry.isDebitEntry()) {
                reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                        journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), journalEntry.getTransactionId(), false,
                        reversalTransactionDate, JournalEntryType.CREDIT, journalEntry.getAmount(), reversalComment,
                        journalEntry.getEntityType(), journalEntry.getEntityId(), journalEntry.getReferenceNumber(),
                        journalEntry.getLoanTransactionId(), journalEntry.getSavingsTransactionId(), journalEntry.getClientTransactionId(),
                        journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
            } else {
                reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                        journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), journalEntry.getTransactionId(), false,
                        reversalTransactionDate, JournalEntryType.DEBIT, journalEntry.getAmount(), reversalComment,
                        journalEntry.getEntityType(), journalEntry.getEntityId(), journalEntry.getReferenceNumber(),
                        journalEntry.getLoanTransactionId(), journalEntry.getSavingsTransactionId(), journalEntry.getClientTransactionId(),
                        journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
            }
            // save the reversal entry
            helper.persistJournalEntry(reversalJournalEntry);
            journalEntry.setReversalJournalEntry(reversalJournalEntry);
            journalEntry.setReversed(true);
            // save the updated journal entry
            helper.persistJournalEntry(journalEntry);
        }
        return reversalTransactionId;

    }

    public String createProvisioningJournalEntries(ProvisioningEntry provisioningEntry) {
        Collection<LoanProductProvisioningEntry> provisioningEntries = provisioningEntry.getLoanProductProvisioningEntries();
        Map<OfficeCurrencyKey, List<LoanProductProvisioningEntry>> officeMap = new HashMap<>();

        for (LoanProductProvisioningEntry entry : provisioningEntries) {
            OfficeCurrencyKey key = new OfficeCurrencyKey(entry.getOffice(), entry.getCurrencyCode());
            if (officeMap.containsKey(key)) {
                List<LoanProductProvisioningEntry> list = officeMap.get(key);
                list.add(entry);
            } else {
                List<LoanProductProvisioningEntry> list = new ArrayList<>();
                list.add(entry);
                officeMap.put(key, list);
            }
        }

        Map<GLAccount, BigDecimal> liabilityMap = new HashMap<>();
        Map<GLAccount, BigDecimal> expenseMap = new HashMap<>();

        for (Map.Entry<OfficeCurrencyKey, List<LoanProductProvisioningEntry>> entry : officeMap.entrySet()) {
            liabilityMap.clear();
            expenseMap.clear();
            for (LoanProductProvisioningEntry lppEntry : entry.getValue()) {
                if (liabilityMap.containsKey(lppEntry.getLiabilityAccount())) {
                    BigDecimal amount = liabilityMap.get(lppEntry.getLiabilityAccount());
                    amount = amount.add(lppEntry.getReservedAmount());
                    liabilityMap.put(lppEntry.getLiabilityAccount(), amount);
                } else {
                    BigDecimal amount = BigDecimal.ZERO.add(lppEntry.getReservedAmount());
                    liabilityMap.put(lppEntry.getLiabilityAccount(), amount);
                }

                if (expenseMap.containsKey(lppEntry.getExpenseAccount())) {
                    BigDecimal amount = expenseMap.get(lppEntry.getExpenseAccount());
                    amount = amount.add(lppEntry.getReservedAmount());
                    expenseMap.put(lppEntry.getExpenseAccount(), amount);
                } else {
                    BigDecimal amount = BigDecimal.ZERO.add(lppEntry.getReservedAmount());
                    expenseMap.put(lppEntry.getExpenseAccount(), amount);
                }
            }
            createJournalEntry(provisioningEntry.getCreatedDate(), provisioningEntry.getId(), entry.getKey().office,
                    entry.getKey().currency, liabilityMap, expenseMap);
        }
        return "P" + provisioningEntry.getId();
    }

    private void createJournalEntry(LocalDate transactionDate, Long entryId, Office office, String currencyCode,
            Map<GLAccount, BigDecimal> liabilityMap, Map<GLAccount, BigDecimal> expenseMap) {
        for (Map.Entry<GLAccount, BigDecimal> entry : liabilityMap.entrySet()) {
            this.helper.createProvisioningCreditJournalEntry(transactionDate, entryId, office, currencyCode, entry.getKey(),
                    entry.getValue());
        }
        for (Map.Entry<GLAccount, BigDecimal> entry : expenseMap.entrySet()) {
            this.helper.createProvisioningDebitJournalEntry(transactionDate, entryId, office, currencyCode, entry.getKey(),
                    entry.getValue());
        }
    }

    private void validateCommentForReversal(final String reversalComment) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();

        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLJournalEntry");

        baseDataValidator.reset().parameter("comments").value(reversalComment).notExceedingLengthOf(500);

        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.",
                    dataValidationErrors);
        }
    }

    @Transactional
    @Override
    public void createJournalEntriesForLoan(final AccountingBridgeDataDTO accountingBridgeData) {
        final boolean cashBasedAccountingEnabled = accountingBridgeData.isCashBasedAccountingEnabled();
        final boolean upfrontAccrualBasedAccountingEnabled = accountingBridgeData.isUpfrontAccrualBasedAccountingEnabled();
        final boolean periodicAccrualBasedAccountingEnabled = accountingBridgeData.isPeriodicAccrualBasedAccountingEnabled();

        if (cashBasedAccountingEnabled || upfrontAccrualBasedAccountingEnabled || periodicAccrualBasedAccountingEnabled) {
            final LoanDTO loanDTO = this.helper.populateLoanDtoFromDTO(accountingBridgeData);
            final AccountingProcessorForLoan accountingProcessorForLoan = this.accountingProcessorForLoanFactory
                    .determineProcessor(loanDTO);
            accountingProcessorForLoan.createJournalEntriesForLoan(loanDTO);
        }
    }

    @Transactional
    @Override
    public void createJournalEntriesForSavings(final Map<String, Object> accountingBridgeData) {

        final boolean cashBasedAccountingEnabled = (Boolean) accountingBridgeData.get("cashBasedAccountingEnabled");
        final boolean accrualBasedAccountingEnabled = (Boolean) accountingBridgeData.get("accrualBasedAccountingEnabled");

        if (cashBasedAccountingEnabled || accrualBasedAccountingEnabled) {
            final SavingsDTO savingsDTO = this.helper.populateSavingsDtoFromMap(accountingBridgeData, cashBasedAccountingEnabled,
                    accrualBasedAccountingEnabled);
            final AccountingProcessorForSavings accountingProcessorForSavings = this.accountingProcessorForSavingsFactory
                    .determineProcessor(savingsDTO);
            accountingProcessorForSavings.createJournalEntriesForSavings(savingsDTO);
            // the processors persist savings entries without flushing each one; flush them together, so they are in
            // the database when this returns, as they were when every entry was flushed on its own
            this.glJournalEntryRepository.flush();
        }
    }

    @Transactional
    @Override
    public void createJournalEntriesForShares(final Map<String, Object> accountingBridgeData) {

        final boolean cashBasedAccountingEnabled = (Boolean) accountingBridgeData.get("cashBasedAccountingEnabled");
        final boolean accrualBasedAccountingEnabled = (Boolean) accountingBridgeData.get("accrualBasedAccountingEnabled");

        if (cashBasedAccountingEnabled) {
            final SharesDTO sharesDTO = this.helper.populateSharesDtoFromMap(accountingBridgeData, cashBasedAccountingEnabled,
                    accrualBasedAccountingEnabled);
            final AccountingProcessorForShares accountingProcessorForShares = this.accountingProcessorForSharesFactory
                    .determineProcessor(sharesDTO);
            accountingProcessorForShares.createJournalEntriesForShares(sharesDTO);
        }

    }

    @Override
    public void revertShareAccountJournalEntries(final List<Long> transactionIds, final LocalDate transactionDate) {
        for (Long shareTransactionId : transactionIds) {
            String transactionId = AccountingProcessorHelper.SHARE_TRANSACTION_IDENTIFIER + shareTransactionId;
            List<JournalEntry> journalEntries = this.glJournalEntryRepository.findJournalEntries(transactionId,
                    PortfolioProductType.SHARES.getValue());
            if (journalEntries == null || journalEntries.isEmpty()) {
                continue;
            }
            final Long officeId = journalEntries.get(0).getOffice().getId();
            final String reversalTransactionId = generateTransactionId(officeId);
            for (final JournalEntry journalEntry : journalEntries) {
                JournalEntry reversalJournalEntry;
                String reversalComment = "Reversal entry for Journal Entry with id  :" + journalEntry.getId() + " and transaction Id "
                        + journalEntry.getTransactionId();
                if (journalEntry.isDebitEntry()) {
                    reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                            journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), reversalTransactionId, false, transactionDate,
                            JournalEntryType.CREDIT, journalEntry.getAmount(), reversalComment, journalEntry.getEntityType(),
                            journalEntry.getEntityId(), journalEntry.getReferenceNumber(), journalEntry.getLoanTransactionId(),
                            journalEntry.getSavingsTransactionId(), journalEntry.getClientTransactionId(),
                            journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
                } else {
                    reversalJournalEntry = JournalEntry.createNew(journalEntry.getOffice(), journalEntry.getPaymentDetail(),
                            journalEntry.getGlAccount(), journalEntry.getCurrencyCode(), reversalTransactionId, false, transactionDate,
                            JournalEntryType.DEBIT, journalEntry.getAmount(), reversalComment, journalEntry.getEntityType(),
                            journalEntry.getEntityId(), journalEntry.getReferenceNumber(), journalEntry.getLoanTransactionId(),
                            journalEntry.getSavingsTransactionId(), journalEntry.getClientTransactionId(),
                            journalEntry.getShareTransactionId(), journalEntry.getDepartmentId());
                }
                // save the reversal entry
                helper.persistJournalEntry(reversalJournalEntry);
                journalEntry.setReversalJournalEntry(reversalJournalEntry);
                journalEntry.setReversed(true);
                // save the updated journal entry
                helper.persistJournalEntry(journalEntry);
            }
        }
    }

    private void validateBusinessRulesForJournalEntries(final JournalEntryCommand command) {
        // check if date of Journal entry is valid
        final LocalDate transactionDate = command.getTransactionDate();
        // shouldn't be in the future
        if (DateUtils.isDateInTheFuture(transactionDate)) {
            throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.FUTURE_DATE, transactionDate, null, null);
        }
        // shouldn't be before an accounting closure of any office receiving entries
        for (final Long entryOfficeId : collectEffectiveEntryOfficeIds(command)) {
            final GLClosure latestGLClosure = this.glClosureRepository.getLatestGLClosureByBranch(entryOfficeId);
            if (latestGLClosure != null) {
                if (!DateUtils.isBefore(latestGLClosure.getClosingDate(), transactionDate)) {
                    throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.ACCOUNTING_CLOSED, latestGLClosure.getClosingDate(),
                            null, null);
                }
            }
        }

        // check if credits and debits are valid
        final SingleDebitOrCreditEntryCommand[] credits = command.getCredits();
        final SingleDebitOrCreditEntryCommand[] debits = command.getDebits();

        // atleast one debit or credit must be present
        if (credits == null || credits.length == 0 || debits == null || debits.length == 0) {
            throw new JournalEntryInvalidException(GlJournalEntryInvalidReason.NO_DEBITS_OR_CREDITS, null, null, null);
        }

        checkDebitAndCreditAmounts(credits, debits);
    }

    /**
     * Distinct offices that will receive journal entry lines: each line's explicit officeId, falling back to the header
     * officeId for lines without one.
     */
    private Set<Long> collectEffectiveEntryOfficeIds(final JournalEntryCommand command) {
        final Set<Long> officeIds = new LinkedHashSet<>();
        addEffectiveLineOfficeIds(command.getDebits(), command.getOfficeId(), officeIds);
        addEffectiveLineOfficeIds(command.getCredits(), command.getOfficeId(), officeIds);
        if (officeIds.isEmpty() && command.getOfficeId() != null) {
            officeIds.add(command.getOfficeId());
        }
        return officeIds;
    }

    private void addEffectiveLineOfficeIds(final SingleDebitOrCreditEntryCommand[] lines, final Long defaultOfficeId,
            final Set<Long> officeIds) {
        if (lines == null) {
            return;
        }
        for (final SingleDebitOrCreditEntryCommand line : lines) {
            final Long effectiveOfficeId = line.getOfficeId() != null ? line.getOfficeId() : defaultOfficeId;
            if (effectiveOfficeId != null) {
                officeIds.add(effectiveOfficeId);
            }
        }
    }

    private Map<Long, Office> resolveEntryOffices(final JournalEntryCommand command, final Office defaultOffice) {
        final Map<Long, Office> offices = new LinkedHashMap<>();
        for (final Long entryOfficeId : collectEffectiveEntryOfficeIds(command)) {
            if (entryOfficeId.equals(defaultOffice.getId())) {
                offices.put(entryOfficeId, defaultOffice);
            } else {
                offices.put(entryOfficeId, this.officeRepositoryWrapper.findOneWithNotFoundDetection(entryOfficeId));
            }
        }
        return offices;
    }

    /**
     * Posting, reversing or re-narrating a manual journal entry, in one office or several, is allowed without extra
     * checks when every office of the entry falls inside the user's office hierarchy. Otherwise cross-branch servicing
     * must be enabled and the user needs the TRANSACT_CROSSOFFICE permission.
     */
    private void validateJournalEntryOfficesAllowed(final Collection<Office> offices) {
        final AppUser user = this.context.authenticatedUser();
        final String userHierarchy = user.getOffice().getHierarchy();
        boolean allWithinUserHierarchy = true;
        for (final Office entryOffice : offices) {
            if (!entryOffice.getHierarchy().startsWith(userHierarchy)) {
                allWithinUserHierarchy = false;
                break;
            }
        }
        if (allWithinUserHierarchy) {
            return;
        }
        if (!this.crossBranchTransactionAccessService.isCrossBranchTransactionEnabledForCurrentUser()) {
            throw new NoAuthorizationException(
                    "Journal entries targeting offices outside the user's hierarchy require cross-branch servicing and the TRANSACT_CROSSOFFICE permission.");
        }
    }

    private void validateOfficesOfEntriesAllowed(final Collection<JournalEntry> journalEntries) {
        validateJournalEntryOfficesAllowed(journalEntries.stream().map(JournalEntry::getOffice).toList());
    }

    /**
     * Balances each office of a multi-office (inter-branch) manual journal entry by posting bridging legs to the
     * configured inter-branch clearing account, all under the same transactionId. With exactly two unbalanced offices
     * the imbalance is bridged automatically; anything else must be balanced per office by the caller.
     */
    private void saveInterBranchClearingEntries(final JournalEntryCommand command, final Office defaultOffice,
            final Map<Long, Office> entryOffices, final String currencyCode, final LocalDate transactionDate, final String transactionId,
            final String referenceNumber) {

        final Map<Long, BigDecimal> netDebitPerOffice = new LinkedHashMap<>();
        accumulateNetDebits(command.getDebits(), command.getOfficeId(), netDebitPerOffice, false);
        accumulateNetDebits(command.getCredits(), command.getOfficeId(), netDebitPerOffice, true);

        final Map<Long, BigDecimal> unbalanced = new LinkedHashMap<>();
        for (final Map.Entry<Long, BigDecimal> entry : netDebitPerOffice.entrySet()) {
            if (entry.getValue().compareTo(BigDecimal.ZERO) != 0) {
                unbalanced.put(entry.getKey(), entry.getValue());
            }
        }
        if (unbalanced.isEmpty()) {
            return;
        }
        if (unbalanced.size() != 2) {
            throw new GeneralPlatformDomainRuleException("error.msg.glJournalEntry.interbranch.offices.not.balanced",
                    "Inter-branch journal entries must balance per office, or span exactly two unbalanced offices for automatic clearing.");
        }

        final List<Long> unbalancedOfficeIds = new ArrayList<>(unbalanced.keySet());
        final Long firstOfficeId = unbalancedOfficeIds.get(0);
        final Long secondOfficeId = unbalancedOfficeIds.get(1);
        // total transaction is balanced, so the two office imbalances are equal and opposite
        final GLAccount clearingAccount = this.interBranchGlAccountReadService.resolveClearingAccount(firstOfficeId, secondOfficeId,
                currencyCode);
        validateGLAccountForTransaction(clearingAccount);

        for (final Long unbalancedOfficeId : unbalancedOfficeIds) {
            final BigDecimal netDebit = unbalanced.get(unbalancedOfficeId);
            final JournalEntryType clearingType = netDebit.compareTo(BigDecimal.ZERO) > 0 ? JournalEntryType.CREDIT
                    : JournalEntryType.DEBIT;
            final BigDecimal clearingAmount = netDebit.abs();
            final Office entryOffice = entryOffices.get(unbalancedOfficeId);

            final JournalEntry clearingEntry = JournalEntry.createNew(entryOffice, null, clearingAccount, currencyCode, transactionId, true,
                    transactionDate, clearingType, clearingAmount, "Inter-branch clearing", null, null, referenceNumber, null, null, null,
                    null, null);
            clearingEntry.updateTransactionComment(command.getComments());
            helper.persistJournalEntry(clearingEntry);
        }
    }

    private void accumulateNetDebits(final SingleDebitOrCreditEntryCommand[] lines, final Long defaultOfficeId,
            final Map<Long, BigDecimal> netDebitPerOffice, final boolean isCredit) {
        if (lines == null) {
            return;
        }
        for (final SingleDebitOrCreditEntryCommand line : lines) {
            final Long effectiveOfficeId = line.getOfficeId() != null ? line.getOfficeId() : defaultOfficeId;
            final BigDecimal signedAmount = isCredit ? line.getAmount().negate() : line.getAmount();
            netDebitPerOffice.merge(effectiveOfficeId, signedAmount, BigDecimal::add);
        }
    }

    private void saveAllDebitOrCreditEntries(final JournalEntryCommand command, final Office office, final PaymentDetail paymentDetail,
            final String currencyCode, final LocalDate transactionDate,
            final SingleDebitOrCreditEntryCommand[] singleDebitOrCreditEntryCommands, final String transactionId,
            final JournalEntryType type, final String referenceNumber, final ExternalAssetOwner externalAssetOwner) {
        final boolean manualEntry = true;

        /* Validate current code is appropriate */
        this.organisationCurrencyRepository.findOneWithNotFoundDetection(currencyCode);

        for (final SingleDebitOrCreditEntryCommand singleDebitOrCreditEntryCommand : singleDebitOrCreditEntryCommands) {
            final GLAccount glAccount = this.glAccountRepository.findById(singleDebitOrCreditEntryCommand.getGlAccountId())
                    .orElseThrow(() -> new GLAccountNotFoundException(singleDebitOrCreditEntryCommand.getGlAccountId()));

            validateGLAccountForTransaction(glAccount);

            // Inter-branch support: a line may target a different office than the header office
            final Office entryOffice;
            if (singleDebitOrCreditEntryCommand.getOfficeId() == null
                    || singleDebitOrCreditEntryCommand.getOfficeId().equals(office.getId())) {
                entryOffice = office;
            } else {
                entryOffice = this.officeRepositoryWrapper.findOneWithNotFoundDetection(singleDebitOrCreditEntryCommand.getOfficeId());
            }

            if (this.configurationReadPlatformService
                    .retrieveGlobalConfiguration(MicropayGlobalConfigurationConstants.ENABLE_REQUIRE_DEPARTMENT_ON_MANUAL_JOURNAL_PL_LINES)
                    .isEnabled()) {
                final GLAccountType accountType = GLAccountType.fromInt(glAccount.getType());
                if (accountType.isIncomeType() || accountType.isExpenseType()) {
                    if (singleDebitOrCreditEntryCommand.getDepartmentId() == null) {
                        throw new GeneralPlatformDomainRuleException("error.msg.journalentry.department.required.for.pl.line",
                                "Department is required for income and expense journal entry lines.");
                    }
                }
            }

            if (singleDebitOrCreditEntryCommand.getDepartmentId() != null) {
                this.officeDepartmentMappingValidator.validateDepartmentAvailableForOffice(
                        singleDebitOrCreditEntryCommand.getDepartmentId(), entryOffice.getId(), transactionDate);
            }

            // Top-level comments = shared transaction memo; per-line comments = line description only
            final String transactionComment = command.getComments();
            final String lineComments = StringUtils.isBlank(singleDebitOrCreditEntryCommand.getComments()) ? null
                    : singleDebitOrCreditEntryCommand.getComments();

            final JournalEntry glJournalEntry = JournalEntry.createNew(entryOffice, paymentDetail, glAccount, currencyCode, transactionId,
                    manualEntry, transactionDate, type, singleDebitOrCreditEntryCommand.getAmount(), lineComments, null, null,
                    referenceNumber, null, null, null, null, singleDebitOrCreditEntryCommand.getDepartmentId());
            glJournalEntry.updateTransactionComment(transactionComment);
            helper.persistJournalEntry(glJournalEntry);

            accountingService.createMappingToOwner(externalAssetOwner, glJournalEntry);
        }
    }

    /**
     * TODO: Need a better implementation with guaranteed uniqueness (but not a long UUID)...maybe something tied to
     * system clock..
     */
    private String generateTransactionId(final Long officeId) {
        final AppUser user = this.context.authenticatedUser();
        final Long time = System.currentTimeMillis();
        final String uniqueVal = String.valueOf(time) + user.getId() + officeId;
        return Long.toHexString(Long.parseLong(uniqueVal));
    }

    private PlatformDataIntegrityException handleJournalEntryDataIntegrityIssues(final Throwable realCause,
            final NonTransientDataAccessException dve) {
        log.error("Error occurred.", dve);
        throw ErrorHandler.getMappable(dve, "error.msg.glJournalEntry.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource Journal Entry: " + realCause.getMessage());
    }

    @Transactional
    @Override
    public CommandProcessingResult defineOpeningBalance(final JsonCommand command) {
        try {
            final JournalEntryCommand journalEntryCommand = this.fromApiJsonDeserializer.commandFromApiJson(command.json());
            journalEntryCommand.validateForOpeningBalance();

            final FinancialActivityAccount financialActivityAccountId = this.financialActivityAccountRepositoryWrapper
                    .findByFinancialActivityTypeWithNotFoundDetection(300);
            final Long contraId = financialActivityAccountId.getGlAccount().getId();
            if (contraId == null) {
                throw new GeneralPlatformDomainRuleException(
                        "error.msg.financial.activity.mapping.opening.balance.contra.account.cannot.be.null",
                        "Opening balances contra account (financial activity mapping 300) is not set",
                        "office-opening-balances-contra-account");
            }

            validateJournalEntriesArePostedBefore(contraId);

            // check office is valid
            final Long officeId = command.longValueOfParameterNamed(JournalEntryJsonInputParams.OFFICE_ID.getValue());
            final Office office = this.officeRepositoryWrapper.findOneWithNotFoundDetection(officeId);
            validateJournalEntryOfficesAllowed(List.of(office));
            final String currencyCode = command.stringValueOfParameterNamed(JournalEntryJsonInputParams.CURRENCY_CODE.getValue());

            validateBusinessRulesForJournalEntries(journalEntryCommand);

            // the entries are saved in the header office, so lines may not name any other office
            if (!collectEffectiveEntryOfficeIds(journalEntryCommand).equals(Set.of(officeId))) {
                throw new GeneralPlatformDomainRuleException("error.msg.glJournalEntry.openingbalance.single.office.only",
                        "Opening balance journal entries must target a single office.");
            }

            /*
             * revert old journal entries
             */
            final List<String> transactionIdsToBeReversed = this.glJournalEntryRepository.findNonReversedContraTransactionIds(contraId,
                    officeId);
            for (String transactionId : transactionIdsToBeReversed) {
                final List<JournalEntry> journalEntries = this.glJournalEntryRepository
                        .findUnReversedManualJournalEntriesByTransactionId(transactionId);
                revertJournalEntry(journalEntries, "defining opening balance");
            }

            /* Set a transaction Id and save these Journal entries */
            final LocalDate transactionDate = command
                    .localDateValueOfParameterNamed(JournalEntryJsonInputParams.TRANSACTION_DATE.getValue());
            final String transactionId = generateTransactionId(officeId);

            saveAllDebitOrCreditOpeningBalanceEntries(journalEntryCommand, office, currencyCode, transactionDate,
                    journalEntryCommand.getDebits(), transactionId, JournalEntryType.DEBIT, contraId);

            saveAllDebitOrCreditOpeningBalanceEntries(journalEntryCommand, office, currencyCode, transactionDate,
                    journalEntryCommand.getCredits(), transactionId, JournalEntryType.CREDIT, contraId);

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withOfficeId(officeId) //
                    .withTransactionId(transactionId) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            final Throwable throwable = dve.getMostSpecificCause();
            throw handleJournalEntryDataIntegrityIssues(throwable, dve);
        }
    }

    private void saveAllDebitOrCreditOpeningBalanceEntries(final JournalEntryCommand command, final Office office,
            final String currencyCode, final LocalDate transactionDate,
            final SingleDebitOrCreditEntryCommand[] singleDebitOrCreditEntryCommands, final String transactionId,
            final JournalEntryType type, final Long contraAccountId) {

        final boolean manualEntry = true;
        final GLAccount contraAccount = this.glAccountRepository.findById(contraAccountId)
                .orElseThrow(() -> new GLAccountNotFoundException(contraAccountId));
        if (!GLAccountType.fromInt(contraAccount.getType()).isEquityType()) {
            throw new GeneralPlatformDomainRuleException(
                    "error.msg.configuration.opening.balance.contra.account.value.is.invalid.account.type",
                    "Opening balances contra account (financial activity mapping 300) is not an equity account", contraAccountId);
        }
        validateGLAccountForTransaction(contraAccount);
        final JournalEntryType contraType = getContraType(type);
        final String transactionComment = command.getComments();

        /* Validate current code is appropriate */
        this.organisationCurrencyRepository.findOneWithNotFoundDetection(currencyCode);

        for (final SingleDebitOrCreditEntryCommand singleDebitOrCreditEntryCommand : singleDebitOrCreditEntryCommands) {
            final GLAccount glAccount = this.glAccountRepository.findById(singleDebitOrCreditEntryCommand.getGlAccountId())
                    .orElseThrow(() -> new GLAccountNotFoundException(singleDebitOrCreditEntryCommand.getGlAccountId()));

            validateGLAccountForTransaction(glAccount);

            final String lineComments = StringUtils.isBlank(singleDebitOrCreditEntryCommand.getComments()) ? null
                    : singleDebitOrCreditEntryCommand.getComments();

            final JournalEntry glJournalEntry = JournalEntry.createNew(office, null, glAccount, currencyCode, transactionId, manualEntry,
                    transactionDate, type, singleDebitOrCreditEntryCommand.getAmount(), lineComments, null, null, null, null, null, null,
                    null);
            glJournalEntry.updateTransactionComment(transactionComment);
            helper.persistJournalEntry(glJournalEntry);

            final JournalEntry contraEntry = JournalEntry.createNew(office, null, contraAccount, currencyCode, transactionId, manualEntry,
                    transactionDate, contraType, singleDebitOrCreditEntryCommand.getAmount(), lineComments, null, null, null, null, null,
                    null, null);
            contraEntry.updateTransactionComment(transactionComment);
            helper.persistJournalEntry(contraEntry);
        }
    }

    private JournalEntryType getContraType(final JournalEntryType type) {
        final JournalEntryType contraType;
        if (type.isCreditType()) {
            contraType = JournalEntryType.DEBIT;
        } else {
            contraType = JournalEntryType.CREDIT;
        }
        return contraType;
    }

    private void validateJournalEntriesArePostedBefore(final Long contraId) {
        final List<String> transactionIds = this.glJournalEntryRepository.findNonContraTransactionIds(contraId);
        if (!CollectionUtils.isEmpty(transactionIds)) {
            throw new GeneralPlatformDomainRuleException("error.msg.journalentry.defining.openingbalance.not.allowed",
                    "Defining Opening balances not allowed after journal entries posted", transactionIds);
        }
    }

    @Override
    public void createJournalEntriesForClientTransactions(Map<String, Object> accountingBridgeData) {
        final ClientTransactionDTO clientTransactionDTO = this.helper.populateClientTransactionDtoFromMap(accountingBridgeData);
        accountingProcessorForClientTransactions.createJournalEntriesForClientTransaction(clientTransactionDTO);
    }

    @Override
    public void createJournalEntriesForLoanTransaction(final AccountingBridgeDataDTO accountingBridgeData,
            final boolean isLoanToLoanTransfer) {
        if (!accountingBridgeData.isCashBasedAccountingEnabled() && !accountingBridgeData.isUpfrontAccrualBasedAccountingEnabled()
                && !accountingBridgeData.isPeriodicAccrualBasedAccountingEnabled()) {
            return;
        }

        if (isLoanToLoanTransfer) {
            accountingBridgeData.getNewLoanTransactions().forEach(tx -> tx.setLoanToLoanTransfer(true));
        }

        this.createJournalEntriesForLoan(accountingBridgeData);
    }

    @Transactional
    public void createJournalEntriesForLoanTransaction(final LoanTransaction loanTransaction, final boolean isAccountTransfer,
            final boolean isLoanToLoanTransfer) {
        final Loan loan = loanTransaction.getLoan();

        // Check if accounting is enabled for this loan
        if (!loan.isCashBasedAccountingEnabledOnLoanProduct() && !loan.isUpfrontAccrualAccountingEnabledOnLoanProduct()
                && !loan.isPeriodicAccrualAccountingEnabledOnLoanProduct()) {
            return; // No accounting enabled, skip journal entry creation
        }

        final AccountingBridgeDataDTO accountingBridgeData = createAccountingBridgeDataForSingleTransaction(loanTransaction,
                isAccountTransfer);

        if (isLoanToLoanTransfer) {
            accountingBridgeData.getNewLoanTransactions().forEach(tx -> tx.setLoanToLoanTransfer(true));
        }

        this.createJournalEntriesForLoan(accountingBridgeData);
    }

    @Transactional
    public void createJournalEntriesForExternalOwnerTransfer(final Loan loan, final ExternalAssetOwnerTransfer externalAssetOwnerTransfer,
            final ExternalAssetOwner previousOwner) {
        final boolean isBuyback = externalAssetOwnerTransfer.getStatus().name().contains("BUYBACK");

        if (isBuyback) {
            this.accountingService.createJournalEntriesForBuybackAssetTransfer(loan, externalAssetOwnerTransfer);
        } else {
            this.accountingService.createJournalEntriesForSaleAssetTransfer(loan, externalAssetOwnerTransfer, previousOwner);
        }
    }

    /**
     * Create AccountingBridgeDataDTO for a single loan transaction This converts a single LoanTransaction to the format
     * expected by existing journal entry logic
     */
    private AccountingBridgeDataDTO createAccountingBridgeDataForSingleTransaction(final LoanTransaction loanTransaction,
            final boolean isAccountTransfer) {
        final Loan loan = loanTransaction.getLoan();
        final String currencyCode = loan.getCurrencyCode();

        final AccountingBridgeLoanTransactionDTO transactionDTO = convertToAccountingBridgeTransaction(loanTransaction);

        final List<AccountingBridgeLoanTransactionDTO> transactions = new ArrayList<>();
        transactions.add(transactionDTO);

        boolean wasChargedOffAtTransactionTime = loan.isChargedOff();
        if (loan.isChargedOff() && loan.getChargedOffOnDate() != null) {
            // If transaction date is before charge-off date, treat as non-charged-off
            if (loanTransaction.getTransactionDate().isBefore(loan.getChargedOffOnDate())) {
                wasChargedOffAtTransactionTime = false;
            }
        }

        List<AdvancedMappingtDTO> buydownFeeAdvancedMappingData = null;
        List<AdvancedMappingtDTO> capitalizedIncomeAdvancedMappingData = null;
        if (loanTransaction.isBuyDownFeeAmortization()) {
            buydownFeeAdvancedMappingData = getLoanTransactionClassificationId(loanTransaction);
        } else if (loanTransaction.isCapitalizedIncomeAmortization()) {
            capitalizedIncomeAdvancedMappingData = getLoanTransactionClassificationId(loanTransaction);
        }
        AdvancedMappingtDTO writeOffReasonAdvancedMappingData = null;
        if (loan.isClosedWrittenOff() && loan.getWriteOffReason() != null) {
            writeOffReasonAdvancedMappingData = new AdvancedMappingtDTO(loan.getWriteOffReason().getId(), BigDecimal.ZERO);
        }

        return new AccountingBridgeDataDTO(loan.getId(), loan.productId(), loan.getOfficeId(), currencyCode,
                loan.getSummary().getTotalInterestCharged(), loan.isCashBasedAccountingEnabledOnLoanProduct(),
                loan.isUpfrontAccrualAccountingEnabledOnLoanProduct(), loan.isPeriodicAccrualAccountingEnabledOnLoanProduct(),
                isAccountTransfer, wasChargedOffAtTransactionTime, loan.isFraud(), loan.fetchChargeOffReasonId(), loan.isClosedWrittenOff(),
                transactions, loan.getLoanProductRelatedDetail().isMerchantBuyDownFee(), buydownFeeAdvancedMappingData,
                capitalizedIncomeAdvancedMappingData, writeOffReasonAdvancedMappingData);
    }

    private List<AdvancedMappingtDTO> getLoanTransactionClassificationId(final LoanTransaction loanTransaction) {
        final List<AdvancedMappingtDTO> advancedMappingData = new ArrayList<AdvancedMappingtDTO>();
        if (loanTransaction.isCapitalizedIncomeAmortization() || loanTransaction.isBuyDownFeeAmortization()) {
            final List<LoanAmortizationAllocationMapping> loanTransactionAllocations = loanAmortizationAllocationMappingRepository
                    .fetchLoanTransactionAllocationByAmortizationLoanTransactionId(loanTransaction.getId(),
                            loanTransaction.getLoan().getId());
            loanTransactionAllocations.forEach(loanTransactionAllocation -> {
                final CodeValue classification = loanTransactionRepository
                        .fetchClassificationCodeValueByTransactionId(loanTransactionAllocation.getBaseLoanTransactionId());
                final BigDecimal allocationAmount = loanTransactionAllocation.getAmortizationType().equals(AmortizationType.AM)
                        ? loanTransactionAllocation.getAmount()
                        : loanTransactionAllocation.getAmount().negate();
                if (classification != null) {
                    advancedMappingData.add(new AdvancedMappingtDTO(classification.getId(), allocationAmount));
                } else {
                    advancedMappingData.add(new AdvancedMappingtDTO(null, allocationAmount));
                }
            });
        }
        return advancedMappingData;
    }

    /**
     * Convert LoanTransaction to AccountingBridgeLoanTransactionDTO
     */
    private AccountingBridgeLoanTransactionDTO convertToAccountingBridgeTransaction(LoanTransaction loanTransaction) {
        final MonetaryCurrency currency = loanTransaction.getLoan().getCurrency();
        final AccountingBridgeLoanTransactionDTO transactionDTO = new AccountingBridgeLoanTransactionDTO();

        transactionDTO.setId(loanTransaction.getId());
        transactionDTO.setOfficeId(loanTransaction.getOffice().getId());
        if (loanTransaction.getTransactionOffice() != null) {
            transactionDTO.setTransactionOfficeId(loanTransaction.getTransactionOffice().getId());
        }
        transactionDTO.setType(LoanEnumerations.transactionType(loanTransaction.getTypeOf()));
        transactionDTO.setReversed(loanTransaction.isReversed());
        transactionDTO.setDate(loanTransaction.getTransactionDate());
        transactionDTO.setCurrencyCode(currency.getCode());
        transactionDTO.setAmount(loanTransaction.getAmount());
        transactionDTO.setNetDisbursalAmount(loanTransaction.getLoan().getNetDisbursalAmount());

        // Handle principalPortion for chargeback
        if (transactionDTO.getType().isChargeback() && (loanTransaction.getLoan().getCreditAllocationRules() == null
                || loanTransaction.getLoan().getCreditAllocationRules().isEmpty())) {
            transactionDTO.setPrincipalPortion(loanTransaction.getAmount());
        } else {
            transactionDTO.setPrincipalPortion(loanTransaction.getPrincipalPortion());
        }

        transactionDTO.setInterestPortion(loanTransaction.getInterestPortion());
        transactionDTO.setFeeChargesPortion(loanTransaction.getFeeChargesPortion());
        transactionDTO.setPenaltyChargesPortion(loanTransaction.getPenaltyChargesPortion());
        transactionDTO.setOverPaymentPortion(loanTransaction.getOverPaymentPortion());

        // Handle ChargeRefund transactions
        if (transactionDTO.getType().isChargeRefund()) {
            transactionDTO.setChargeRefundChargeType(loanTransaction.getChargeRefundChargeType());
        }

        if (loanTransaction.getPaymentDetail() != null) {
            transactionDTO.setPaymentTypeId(loanTransaction.getPaymentDetail().getPaymentType().getId());
        }

        // Populate loanChargesPaid from the transaction
        if (!loanTransaction.getLoanChargesPaid().isEmpty()) {
            List<LoanChargePaidByDTO> loanChargesPaidData = new ArrayList<>();
            final MathContext mc = MoneyHelper.getMathContext();
            for (final LoanChargePaidBy chargePaidBy : loanTransaction.getLoanChargesPaid()) {
                final LoanCharge lc = chargePaidBy.getLoanCharge();
                final LoanChargePaidByDTO loanChargePaidData = new LoanChargePaidByDTO();
                loanChargePaidData.setChargeId(lc.getCharge().getId());
                loanChargePaidData.setIsPenalty(lc.isPenaltyCharge());
                loanChargePaidData.setLoanChargeId(lc.getId());
                loanChargePaidData.setAmount(chargePaidBy.getAmount());
                loanChargePaidData.setInstallmentNumber(chargePaidBy.getInstallmentNumber());

                // Pro-rate each TaxComponent's tax proportionally to the paid amount
                final BigDecimal chargeAmount = lc.getAmount();
                final BigDecimal paidAmount = chargePaidBy.getAmount();
                if (chargeAmount != null && chargeAmount.compareTo(BigDecimal.ZERO) > 0 && !lc.getTaxDetails().isEmpty()) {
                    final List<ChargeTaxDetailDTO> taxDetails = new ArrayList<>();
                    for (LoanChargeTaxDetails taxDetail : lc.getTaxDetails()) {
                        if (taxDetail.getTaxComponent().getCreditAccount() != null) {
                            final BigDecimal proRatedTax = taxDetail.getAmount().multiply(paidAmount, mc).divide(chargeAmount, mc);
                            taxDetails.add(new ChargeTaxDetailDTO(taxDetail.getTaxComponent().getCreditAccount().getId(), proRatedTax));
                        }
                    }
                    loanChargePaidData.setTaxDetails(taxDetails);
                }

                loanChargesPaidData.add(loanChargePaidData);
            }
            transactionDTO.setLoanChargesPaid(loanChargesPaidData);
        }

        // Handle chargeback principalPaid/feePaid/penaltyPaid
        if (transactionDTO.getType().isChargeback() && loanTransaction.getOverPaymentPortion() != null
                && loanTransaction.getOverPaymentPortion().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal principalPaid = loanTransaction.getOverPaymentPortion();
            BigDecimal feePaid = BigDecimal.ZERO;
            BigDecimal penaltyPaid = BigDecimal.ZERO;
            if (!loanTransaction.getLoanTransactionToRepaymentScheduleMappings().isEmpty()) {
                principalPaid = loanTransaction.getLoanTransactionToRepaymentScheduleMappings().stream()
                        .map(mapping -> Optional.ofNullable(mapping.getPrincipalPortion()).orElse(BigDecimal.ZERO))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                feePaid = loanTransaction.getLoanTransactionToRepaymentScheduleMappings().stream()
                        .map(mapping -> Optional.ofNullable(mapping.getFeeChargesPortion()).orElse(BigDecimal.ZERO))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                penaltyPaid = loanTransaction.getLoanTransactionToRepaymentScheduleMappings().stream()
                        .map(mapping -> Optional.ofNullable(mapping.getPenaltyChargesPortion()).orElse(BigDecimal.ZERO))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
            }
            transactionDTO.setPrincipalPaid(principalPaid);
            transactionDTO.setFeePaid(feePaid);
            transactionDTO.setPenaltyPaid(penaltyPaid);
        }

        // Populate loanChargeData for CHARGE_ADJUSTMENT transactions
        LoanTransactionRelation loanTransactionRelation = loanTransaction.getLoanTransactionRelations().stream()
                .filter(e -> LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT.equals(e.getRelationType())).findAny().orElse(null);
        if (loanTransactionRelation != null) {
            LoanCharge loanCharge = loanTransactionRelation.getToCharge();
            transactionDTO.setLoanChargeDTO(new LoanChargeDTO(loanCharge.getCharge().getId(), loanCharge.isPenaltyCharge()));
        }

        // Set loanToLoanTransfer
        transactionDTO.setLoanToLoanTransfer(false);

        return transactionDTO;
    }

    private static class OfficeCurrencyKey {

        final Office office;
        final String currency;

        OfficeCurrencyKey(Office office, String currency) {
            this.office = office;
            this.currency = currency;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof OfficeCurrencyKey copy)) {
                return false;
            }
            return Objects.equals(this.office.getId(), copy.office.getId()) && this.currency.equals(copy.currency);
        }

        @Override
        public int hashCode() {
            return this.office.hashCode() + this.currency.hashCode();
        }
    }

}
