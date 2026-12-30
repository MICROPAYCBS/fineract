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
package com.micropay.fineract.client.service;

import com.google.gson.JsonElement;
import com.micropay.fineract.client.industry.service.ProhibitedIndustryRule;
import com.micropay.fineract.platform.command.MicropayCommandWrapperBuilder;
import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.CommandProcessingService;
import org.apache.fineract.commands.service.CommandWrapperBuilder;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormat;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberManualEntryValidator;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.StatusEnum;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.domain.client.ClientActivateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.client.ClientCreateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.contract.ClientNoteWriteService;
import org.apache.fineract.portfolio.client.contract.ClientSavingsReadService;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientEnumerations;
import org.apache.fineract.portfolio.client.domain.ClientNonPerson;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.portfolio.client.domain.Gender;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.apache.fineract.portfolio.client.exception.ClientActiveForUpdateException;
import org.apache.fineract.portfolio.client.exception.ClientCannotBeDeletedHasAssociatedDataException;
import org.apache.fineract.portfolio.client.exception.ClientCannotBeDeletedHasAssociatedDataException.AssociatedDataType;
import org.apache.fineract.portfolio.client.exception.ClientMustBePendingToBeDeletedException;
import org.apache.fineract.portfolio.client.service.ClientActivationHelper;
import org.apache.fineract.portfolio.client.service.ClientComplianceProfileWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientContactValidationService;
import org.apache.fineract.portfolio.client.service.ClientContactWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientDeleteAssociatedDataValidator;
import org.apache.fineract.portfolio.client.service.ClientFamilyMembersWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientIdentifierValidationService;
import org.apache.fineract.portfolio.client.service.ClientIncomeSourcesWritePlatformService;
import org.apache.fineract.portfolio.client.service.ClientTitleWritePlatformService;
import org.apache.fineract.portfolio.customerclass.domain.CustomerClass;
import org.apache.fineract.portfolio.customerclass.domain.CustomerClassRepository;
import org.apache.fineract.portfolio.customerclass.exception.CustomerClassNotFoundException;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassClientValidationService;
import org.apache.fineract.portfolio.group.domain.Group;
import org.apache.fineract.portfolio.group.domain.GroupRepository;
import org.apache.fineract.portfolio.group.exception.GroupNotFoundException;
import org.apache.fineract.portfolio.subindustry.domain.SubIndustryRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates, updates and deletes clients: Micropay's copy of upstream's ClientCreateUpdateWritePlatformService, used by
 * {@link MicropayClientWritePlatformServiceJpaRepositoryImpl}.
 * <p>
 * Micropay's changes: a new client starts as a draft; Micropay's customer fields (tax number, alternative contacts,
 * sub-industry, customer class, title, nationality, risk profile, marital status); gender as a fixed list (not a code
 * value); contacts, income sources, compliance profile and identifiers sent with the client; the activation checks
 * (contacts, identifiers, customer class, prohibited industry) when a client is created active; no change of legal form
 * on update; and delete of a draft or pending client with no associated data.
 */
@AllArgsConstructor
@Component
@Slf4j
public class MicropayClientCreateUpdateWriteService {

    private final PlatformSecurityContext context;
    private final ClientRepositoryWrapper clientRepository;
    private final ClientNonPersonRepositoryWrapper clientNonPersonRepository;
    private final ClientDeleteAssociatedDataValidator clientDeleteAssociatedDataValidator;
    private final OfficeRepositoryWrapper officeRepositoryWrapper;
    private final ClientNoteWriteService clientNoteWriteService;
    private final GroupRepository groupRepository;
    private final ClientDataValidator fromApiJsonDeserializer;
    private final AccountNumberGeneratorService accountNumberGenerator;
    private final StaffRepositoryWrapper staffRepository;
    private final CodeValueRepositoryWrapper codeValueRepository;
    private final ClientSavingsReadService clientSavingsReadService;
    private final CommandProcessingService commandProcessingService;
    private final ConfigurationDomainService configurationDomainService;
    private final AccountNumberFormatRepositoryWrapper accountNumberFormatRepository;
    private final AccountNumberManualEntryValidator accountNumberManualEntryValidator;
    private final FromJsonHelper fromApiJsonHelper;
    private final MicropayAddressDomainServiceImpl addressDomainService;
    private final ClientFamilyMembersWritePlatformService clientFamilyMembersWritePlatformService;
    private final ClientIncomeSourcesWritePlatformService clientIncomeSourcesWritePlatformService;
    private final ClientComplianceProfileWritePlatformService clientComplianceProfileWritePlatformService;
    private final MicropayClientIdentifierWriteServiceImpl clientIdentifierWriteService;
    private final ClientIdentifierValidationService clientIdentifierValidationService;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    private final ExternalIdFactory externalIdFactory;
    private final ClientActivationHelper clientActivationHelper;
    private final CustomerClassRepository customerClassRepository;
    private final CustomerClassClientValidationService customerClassClientValidationService;
    private final ClientTitleWritePlatformService clientTitleWritePlatformService;
    private final ClientContactValidationService clientContactValidationService;
    private final ClientContactWritePlatformService clientContactWritePlatformService;
    private final SubIndustryRepository subIndustryRepository;
    private final ProhibitedIndustryRule prohibitedIndustryRule;

    @Transactional
    public CommandProcessingResult deleteClient(final Long clientId) {
        try {
            final Client client = this.clientRepository.findOneWithNotFoundDetection(clientId);

            if (!client.isDraftOrPending()) {
                throw new ClientMustBePendingToBeDeletedException(clientId);
            }
            this.clientDeleteAssociatedDataValidator.validateNoAssociatedData(clientId);
            this.clientNoteWriteService.deleteNotesByClient(client);

            final ClientNonPerson clientNonPerson = this.clientNonPersonRepository.findOneByClientId(clientId);
            if (clientNonPerson != null) {
                this.clientNonPersonRepository.delete(clientNonPerson);
            }

            this.clientRepository.delete(client);
            this.clientRepository.flush();
            return new CommandProcessingResultBuilder() //
                    .withOfficeId(client.officeId()) //
                    .withEntityExternalId(client.getExternalId()) //
                    .withClientId(clientId) //
                    .withEntityId(clientId) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            throw deleteDataIntegrityException(clientId, ExceptionUtils.getRootCause(dve), dve);
        }
    }

    private RuntimeException deleteDataIntegrityException(final Long clientId, final Throwable realCause, final Exception dve) {
        final String message = realCause != null ? realCause.getMessage() : null;
        final AssociatedDataType associatedDataType = AssociatedDataType.fromForeignKeyConstraintName(message);
        if (associatedDataType != null) {
            return new ClientCannotBeDeletedHasAssociatedDataException(clientId, associatedDataType);
        }
        log.error("Error occurred.", realCause);
        return ErrorHandler.getMappable(dve, "error.msg.client.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource.");
    }

    @Transactional
    public CommandProcessingResult createClient(final JsonCommand command) {

        try {
            final AppUser currentUser = this.context.authenticatedUser();

            this.fromApiJsonDeserializer.validateForCreate(command.json());

            final Boolean isAddressEnabled = configurationDomainService.isAddressEnabled();

            final Long officeId = command.longValueOfParameterNamed(ClientApiConstants.officeIdParamName);

            final Office clientOffice = this.officeRepositoryWrapper.findOneWithNotFoundDetection(officeId);

            final Long groupId = command.longValueOfParameterNamed(ClientApiConstants.groupIdParamName);

            Group clientParentGroup = null;
            if (groupId != null) {
                clientParentGroup = this.groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
            }

            Staff staff = null;
            final Long staffId = command.longValueOfParameterNamed(ClientApiConstants.staffIdParamName);
            if (staffId != null) {
                staff = this.staffRepository.findByOfficeHierarchyWithNotFoundDetection(staffId, clientOffice.getHierarchy());
            }

            final Integer genderEnum = resolveGenderEnum(command.longValueOfParameterNamed(ClientApiConstants.genderIdParamName));

            CodeValue clientType = null;
            final Long clientTypeId = command.longValueOfParameterNamed(ClientApiConstants.clientTypeIdParamName);
            if (clientTypeId != null) {
                clientType = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CLIENT_TYPE,
                        clientTypeId);
            }

            CodeValue clientClassification = null;
            final Long clientClassificationId = command.longValueOfParameterNamed(ClientApiConstants.clientClassificationIdParamName);
            if (clientClassificationId != null) {
                clientClassification = this.codeValueRepository
                        .findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CLIENT_CLASSIFICATION, clientClassificationId);
            }

            final Long savingsProductId = command.longValueOfParameterNamed(ClientApiConstants.savingsProductIdParamName);
            if (savingsProductId != null) {
                this.clientSavingsReadService.validateSavingsProductExists(savingsProductId);
            }

            boolean isEntity = false;
            LegalForm legalForm = null;
            final Integer legalFormParamValue = command.integerValueOfParameterNamed(ClientApiConstants.legalFormIdParamName);
            if (legalFormParamValue != null) {
                legalForm = LegalForm.fromInt(legalFormParamValue);
                if (legalForm != null) {
                    isEntity = legalForm.isEntity();
                }
            }
            if (legalForm == null) {
                legalForm = LegalForm.PERSON;
            }

            final String accountNo = command.stringValueOfParameterNamed(ClientApiConstants.accountNoParamName);
            this.accountNumberManualEntryValidator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, accountNo);
            final String mobileNo = command.stringValueOfParameterNamed(ClientApiConstants.mobileNoParamName);
            final String emailAddress = command.stringValueOfParameterNamed(ClientApiConstants.emailAddressParamName);
            final String taxIdentificationNumber = command.stringValueOfParameterNamed(ClientApiConstants.taxIdentificationNumberParamName);
            final String alternativeMobileNo = command.stringValueOfParameterNamed(ClientApiConstants.alternativeMobileNoParamName);
            final String alternativeEmailAddress = command.stringValueOfParameterNamed(ClientApiConstants.alternativeEmailAddressParamName);
            final Long subIndustryId = command.longValueOfParameterNamed(ClientApiConstants.subIndustryIdParamName);
            final Long customerClassId = command.longValueOfParameterNamed(ClientApiConstants.customerClassIdParamName);
            final Long titleId = command.longValueOfParameterNamed(ClientApiConstants.titleIdParamName);
            final Long nationalityCountryId = command.longValueOfParameterNamed(ClientApiConstants.nationalityCountryIdParamName);
            final Long customerRiskProfileId = command.longValueOfParameterNamed(ClientApiConstants.customerRiskProfileIdParamName);
            final Long maritalStatusId = command.longValueOfParameterNamed(ClientApiConstants.maritalStatusIdParamName);
            final String firstname = command.stringValueOfParameterNamed(ClientApiConstants.firstnameParamName);
            final String middlename = command.stringValueOfParameterNamed(ClientApiConstants.middlenameParamName);
            final String lastname = command.stringValueOfParameterNamed(ClientApiConstants.lastnameParamName);
            final String fullname = command.stringValueOfParameterNamed(ClientApiConstants.fullnameParamName);
            final boolean isStaff = command.booleanPrimitiveValueOfParameterNamed(ClientApiConstants.isStaffParamName);
            final LocalDate dataOfBirth = command.localDateValueOfParameterNamed(ClientApiConstants.dateOfBirthParamName);

            ClientStatus status = ClientStatus.DRAFT;
            boolean active = false;
            if (command.hasParameter("active")) {
                active = command.booleanPrimitiveValueOfParameterNamed(ClientApiConstants.activeParamName);
            }

            LocalDate activationDate = null;
            LocalDate officeJoiningDate = null;
            if (active) {
                status = ClientStatus.ACTIVE;
                activationDate = command.localDateValueOfParameterNamed(ClientApiConstants.activationDateParamName);
                officeJoiningDate = activationDate;
            }

            LocalDate submittedOnDate = DateUtils.getBusinessLocalDate();
            if (command.hasParameter(ClientApiConstants.submittedOnDateParamName)) {
                submittedOnDate = command.localDateValueOfParameterNamed(ClientApiConstants.submittedOnDateParamName);
            }
            if (active && DateUtils.isAfter(submittedOnDate, activationDate)) {
                submittedOnDate = activationDate;
            }
            final Long savingsAccountId = null;

            final ExternalId externalId = externalIdFactory.createFromCommand(command, ClientApiConstants.externalIdParamName);

            final Client newClient = Client.instance(currentUser, status, clientOffice, clientParentGroup, accountNo, firstname, middlename,
                    lastname, fullname, activationDate, officeJoiningDate, externalId, mobileNo, emailAddress, staff, submittedOnDate,
                    savingsProductId, savingsAccountId, dataOfBirth, genderEnum, clientType, clientClassification, legalForm.getValue(),
                    isStaff);
            fromApiJsonDeserializer.validateClient(newClient.getFullname(), newClient.getFirstname(), newClient.getMiddlename(),
                    newClient.getLastname(), newClient.getSubmittedOnDate(), newClient.getActivationDate(), newClient.getReopenedDate(),
                    newClient.getOffice());
            if (StringUtils.isNotBlank(taxIdentificationNumber)) {
                newClient.setTaxIdentificationNumber(taxIdentificationNumber.trim());
            }
            if (StringUtils.isNotBlank(alternativeMobileNo)) {
                newClient.setAlternativeMobileNo(alternativeMobileNo.trim());
            }
            if (StringUtils.isNotBlank(alternativeEmailAddress)) {
                newClient.setAlternativeEmailAddress(alternativeEmailAddress.trim());
            }
            if (subIndustryId != null) {
                validateSubIndustryExists(subIndustryId);
                newClient.setSubIndustryId(subIndustryId);
            }
            if (active) {
                this.prohibitedIndustryRule.requireAllowedWhenCreatedActive(subIndustryId);
            }
            if (customerClassId != null) {
                newClient.setCustomerClassId(customerClassId);
            }
            if (titleId != null) {
                this.clientTitleWritePlatformService.validateTitleForGender(titleId, genderEnum);
                newClient.updateTitle(titleId);
            }
            if (nationalityCountryId != null) {
                newClient.setNationality(this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.COUNTRY,
                        nationalityCountryId));
            }
            if (customerRiskProfileId != null) {
                newClient.updateCustomerRiskProfile(this.codeValueRepository
                        .findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CUSTOMER_RISK_PROFILE, customerRiskProfileId));
            }
            if (maritalStatusId != null) {
                newClient.updateMaritalStatus(this.codeValueRepository
                        .findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.MARITAL_STATUS, maritalStatusId));
            }

            // Account Number generation
            this.clientRepository.saveAndFlush(newClient);
            if (customerClassId != null) {
                validateCustomerClassAssignment(customerClassId, newClient);
            }
            if (StringUtils.isBlank(accountNo)) {
                AccountNumberFormat accountNumberFormat = this.accountNumberFormatRepository.findByAccountType(EntityAccountType.CLIENT);
                newClient.updateAccountNo(accountNumberGenerator.generate(EntityAccountType.CLIENT, newClient, accountNumberFormat));
                this.clientRepository.saveAndFlush(newClient);
            }

            boolean rollbackTransaction = false;
            if (newClient.isActive()) {
                this.clientActivationHelper.validateParentGroupRulesBeforeClientActivation(newClient);
                this.clientActivationHelper.runEntityDatatableCheck(newClient.getId(), newClient.getLegalForm());
                // Creating an active client also stands for the Micropay submit step:
                // require SUBMIT_CLIENT and honour maker-checker on it, as for command=submit.
                final CommandWrapper submitWrapper = new MicropayCommandWrapperBuilder().submitClient(null).build();
                rollbackTransaction = this.commandProcessingService.validateRollbackCommand(submitWrapper, currentUser);
                final CommandWrapper commandWrapper = new CommandWrapperBuilder().activateClient(null).build();
                rollbackTransaction |= this.commandProcessingService.validateRollbackCommand(commandWrapper, currentUser);
            }
            this.clientRepository.saveAndFlush(newClient);

            final Locale locale = command.extractLocale();
            final DateTimeFormatter fmt = DateTimeFormatter.ofPattern(command.dateFormat()).withLocale(locale);
            CommandProcessingResult result = this.clientActivationHelper.openSavingsAccount(newClient, fmt);
            if (result.getSavingsId() != null) {
                this.clientRepository.saveAndFlush(newClient);
            }

            if (isEntity) {
                extractAndCreateClientNonPerson(newClient, command);
            }

            if (isAddressEnabled) {
                this.addressDomainService.addClientAddresses(newClient, command);
            }

            if (command.arrayOfParameterNamed("familyMembers") != null) {
                this.clientFamilyMembersWritePlatformService.addClientFamilyMember(newClient, command);
            }

            if (command.arrayOfParameterNamed(ClientApiConstants.contacts) != null) {
                this.clientContactWritePlatformService.addClientContacts(newClient, command);
            }

            if (command.arrayOfParameterNamed(ClientApiConstants.incomeSources) != null) {
                this.clientIncomeSourcesWritePlatformService.addClientIncomeSources(newClient, command);
            }

            if (command.parameterExists(ClientApiConstants.complianceProfile)) {
                this.clientComplianceProfileWritePlatformService.saveComplianceProfile(newClient, command);
            }

            if (command.arrayOfParameterNamed(ClientApiConstants.clientIdentifiers) != null) {
                this.clientIdentifierWriteService.addClientIdentifiers(newClient, command);
            }

            if (newClient.isActive()) {
                this.clientContactValidationService.validateMandatoryContactsForClient(newClient.getId());
                this.clientIdentifierValidationService.validateAtLeastOneIdentifierForPersonClient(newClient.getId(),
                        newClient.getLegalForm());
            }

            if (newClient.getCustomerClassId() != null && newClient.isActive()) {
                validateCustomerClassReadinessForActivation(newClient);
            }

            if (command.parameterExists(ClientApiConstants.datatables)) {
                this.entityDatatableChecksWritePlatformService.saveDatatables(StatusEnum.CREATE.getValue(), EntityTables.CLIENT.getName(),
                        newClient.getId(), null, command.arrayOfParameterNamed(ClientApiConstants.datatables));
            }

            legalForm = LegalForm.fromInt(newClient.getLegalForm());
            entityDatatableChecksWritePlatformService.runTheCheck(newClient.getId(), EntityTables.CLIENT.getName(),
                    StatusEnum.CREATE.getValue(), EntityTables.CLIENT.getForeignKeyColumnNameOnDatatable(), legalForm.getLabel());
            businessEventNotifierService.notifyPostBusinessEvent(new ClientCreateBusinessEvent(newClient));
            if (newClient.isActive()) {
                businessEventNotifierService.notifyPostBusinessEvent(new ClientActivateBusinessEvent(newClient));
            }

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityExternalId(newClient.getExternalId()) //
                    .withOfficeId(clientOffice.getId()) //
                    .withClientId(newClient.getId()) //
                    .withGroupId(groupId) //
                    .withEntityId(newClient.getId()) //
                    .withSavingsId(result.getSavingsId()) //
                    .setRollbackTransaction(rollbackTransaction) //
                    .setRollbackTransaction(result.isRollbackTransaction()) //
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

    /**
     * This method extracts ClientNonPerson details from Client command and creates a new ClientNonPerson record
     */
    public void extractAndCreateClientNonPerson(Client client, JsonCommand command) {
        final JsonElement clientNonPersonElement = this.fromApiJsonHelper
                .parse(command.jsonFragment(ClientApiConstants.clientNonPersonDetailsParamName));

        if (clientNonPersonElement != null && !clientNonPersonElement.isJsonNull() && !isEmpty(clientNonPersonElement)) {
            final String incorpNumber = this.fromApiJsonHelper.extractStringNamed(ClientApiConstants.incorpNumberParamName,
                    clientNonPersonElement);
            final String remarks = this.fromApiJsonHelper.extractStringNamed(ClientApiConstants.remarksParamName, clientNonPersonElement);
            final LocalDate incorpValidityTill = this.fromApiJsonHelper
                    .extractLocalDateNamed(ClientApiConstants.incorpValidityTillParamName, clientNonPersonElement);

            final Long clientNonPersonConstitutionId = this.fromApiJsonHelper.extractLongNamed(ClientApiConstants.constitutionIdParamName,
                    clientNonPersonElement);

            fromApiJsonDeserializer.validateClientNonPersonForCreate(client.getDateOfBirth(), incorpValidityTill,
                    clientNonPersonConstitutionId);
            CodeValue clientNonPersonConstitution = null;
            if (clientNonPersonConstitutionId != null) {
                clientNonPersonConstitution = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(
                        ClientApiConstants.CLIENT_NON_PERSON_CONSTITUTION, clientNonPersonConstitutionId);
            }

            CodeValue clientNonPersonMainBusinessLine = null;
            final Long clientNonPersonMainBusinessLineId = this.fromApiJsonHelper
                    .extractLongNamed(ClientApiConstants.mainBusinessLineIdParamName, clientNonPersonElement);
            if (clientNonPersonMainBusinessLineId != null) {
                clientNonPersonMainBusinessLine = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(
                        ClientApiConstants.CLIENT_NON_PERSON_MAIN_BUSINESS_LINE, clientNonPersonMainBusinessLineId);
            }

            final ClientNonPerson newClientNonPerson = ClientNonPerson.createNew(client, clientNonPersonConstitution,
                    clientNonPersonMainBusinessLine, incorpNumber, incorpValidityTill, remarks);

            this.clientNonPersonRepository.save(newClientNonPerson);
        }
    }

    public boolean isEmpty(final JsonElement element) {
        return element.toString().trim().length() < 4;
    }

    /**
     * The update request without {@code clientNonPersonDetails} if that is null: upstream's validator fails on a null
     * there. Every other null stays, because it clears its field.
     */
    private String withoutNullNonPersonDetails(final String json) {
        final JsonElement request = this.fromApiJsonHelper.parse(json);
        if (request == null || !request.isJsonObject()) {
            return json;
        }
        final JsonElement details = request.getAsJsonObject().get(ClientApiConstants.clientNonPersonDetailsParamName);
        if (details == null || !details.isJsonNull()) {
            return json;
        }
        request.getAsJsonObject().remove(ClientApiConstants.clientNonPersonDetailsParamName);
        return request.toString();
    }

    @Transactional
    public CommandProcessingResult updateClient(final Long clientId, final JsonCommand command) {

        try {
            this.fromApiJsonDeserializer.validateForUpdate(withoutNullNonPersonDetails(command.json()));

            final Client clientForUpdate = this.clientRepository.findOneWithNotFoundDetection(clientId);
            final String clientHierarchy = clientForUpdate.getOffice().getHierarchy();

            this.context.validateAccessRights(clientHierarchy);

            final Map<String, Object> changes = new LinkedHashMap<>(9);

            if (command.isChangeInIntegerParameterNamed(ClientApiConstants.statusParamName, clientForUpdate.getStatus())) {
                final Integer newValue = command.integerValueOfParameterNamed(ClientApiConstants.statusParamName);
                changes.put(ClientApiConstants.statusParamName, ClientEnumerations.status(newValue));
                clientForUpdate.setStatus(ClientStatus.fromInt(newValue).getValue());
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.accountNoParamName, clientForUpdate.getAccountNumber())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.accountNoParamName);
                changes.put(ClientApiConstants.accountNoParamName, newValue);
                clientForUpdate.setAccountNumber(StringUtils.defaultIfEmpty(newValue, null));
            }

            final ExternalId externalId = externalIdFactory.createFromCommand(command, ClientApiConstants.externalIdParamName);
            if (command.isChangeInStringParameterNamed(ClientApiConstants.externalIdParamName,
                    clientForUpdate.getExternalId().getValue())) {
                changes.put(ClientApiConstants.externalIdParamName, externalId.getValue());
                clientForUpdate.setExternalId(externalId);
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.mobileNoParamName, clientForUpdate.getMobileNo())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.mobileNoParamName);
                changes.put(ClientApiConstants.mobileNoParamName, newValue);
                clientForUpdate.setMobileNo(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.emailAddressParamName, clientForUpdate.getEmailAddress())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.emailAddressParamName);
                changes.put(ClientApiConstants.emailAddressParamName, newValue);
                clientForUpdate.setEmailAddress(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.taxIdentificationNumberParamName,
                    clientForUpdate.getTaxIdentificationNumber())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.taxIdentificationNumberParamName);
                changes.put(ClientApiConstants.taxIdentificationNumberParamName, newValue);
                clientForUpdate.setTaxIdentificationNumber(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.alternativeMobileNoParamName,
                    clientForUpdate.getAlternativeMobileNo())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.alternativeMobileNoParamName);
                changes.put(ClientApiConstants.alternativeMobileNoParamName, newValue);
                clientForUpdate.setAlternativeMobileNo(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.alternativeEmailAddressParamName,
                    clientForUpdate.getAlternativeEmailAddress())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.alternativeEmailAddressParamName);
                changes.put(ClientApiConstants.alternativeEmailAddressParamName, newValue);
                clientForUpdate.setAlternativeEmailAddress(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.subIndustryIdParamName, clientForUpdate.getSubIndustryId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.subIndustryIdParamName);
                if (newValue != null) {
                    validateSubIndustryExists(newValue);
                }
                if (clientForUpdate.isActive() || clientForUpdate.isTransferInProgressOrOnHold()) {
                    this.prohibitedIndustryRule.requireAllowed(clientId, newValue);
                }
                changes.put(ClientApiConstants.subIndustryIdParamName, newValue);
                clientForUpdate.setSubIndustryId(newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.customerClassIdParamName, clientForUpdate.getCustomerClassId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.customerClassIdParamName);
                changes.put(ClientApiConstants.customerClassIdParamName, newValue);
                if (newValue != null) {
                    final CustomerClass newCustomerClass = findCustomerClassWithNotFoundDetection(newValue);
                    final Long currentCustomerClassId = clientForUpdate.getCustomerClassId();
                    if (currentCustomerClassId != null && !currentCustomerClassId.equals(newValue)) {
                        this.customerClassClientValidationService
                                .validateReclassification(findCustomerClassWithNotFoundDetection(currentCustomerClassId), newCustomerClass);
                    }
                    this.customerClassClientValidationService.validateAssignment(newCustomerClass, clientForUpdate);
                }
                clientForUpdate.setCustomerClassId(newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.titleIdParamName, clientForUpdate.titleId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.titleIdParamName);
                changes.put(ClientApiConstants.titleIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.nationalityCountryIdParamName,
                    clientForUpdate.nationalityCountryId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.nationalityCountryIdParamName);
                changes.put(ClientApiConstants.nationalityCountryIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.customerRiskProfileIdParamName,
                    clientForUpdate.customerRiskProfileId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.customerRiskProfileIdParamName);
                changes.put(ClientApiConstants.customerRiskProfileIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.maritalStatusIdParamName, clientForUpdate.maritalStatusId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.maritalStatusIdParamName);
                changes.put(ClientApiConstants.maritalStatusIdParamName, newValue);
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.firstnameParamName, clientForUpdate.getFirstname())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.firstnameParamName);
                changes.put(ClientApiConstants.firstnameParamName, newValue);
                clientForUpdate.setFirstname(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.middlenameParamName, clientForUpdate.getMiddlename())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.middlenameParamName);
                changes.put(ClientApiConstants.middlenameParamName, newValue);
                clientForUpdate.setMiddlename(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.lastnameParamName, clientForUpdate.getLastname())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.lastnameParamName);
                changes.put(ClientApiConstants.lastnameParamName, newValue);
                clientForUpdate.setLastname(StringUtils.defaultIfEmpty(newValue, null));
            }

            if (command.isChangeInStringParameterNamed(ClientApiConstants.fullnameParamName, clientForUpdate.getFullname())) {
                final String newValue = command.stringValueOfParameterNamed(ClientApiConstants.fullnameParamName);
                changes.put(ClientApiConstants.fullnameParamName, newValue);
                clientForUpdate.setFullname(newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.staffIdParamName, clientForUpdate.staffId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.staffIdParamName);
                changes.put(ClientApiConstants.staffIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.genderIdParamName, clientForUpdate.genderId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.genderIdParamName);
                changes.put(ClientApiConstants.genderIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.savingsProductIdParamName, clientForUpdate.savingsProductId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.savingsProductIdParamName);
                changes.put(ClientApiConstants.savingsProductIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.clientTypeIdParamName, clientForUpdate.clientTypeId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.clientTypeIdParamName);
                changes.put(ClientApiConstants.clientTypeIdParamName, newValue);
            }

            if (command.isChangeInLongParameterNamed(ClientApiConstants.clientClassificationIdParamName,
                    clientForUpdate.clientClassificationId())) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.clientClassificationIdParamName);
                changes.put(ClientApiConstants.clientClassificationIdParamName, newValue);
            }

            // Micropay: the legal form cannot be changed after creation (legalFormId is not an update parameter), so
            // there is no
            // legal form change here.

            final String dateFormatAsInput = command.dateFormat();
            final String localeAsInput = command.locale();

            if (command.isChangeInLocalDateParameterNamed(ClientApiConstants.activationDateParamName,
                    clientForUpdate.getActivationDate())) {
                final String valueAsInput = command.stringValueOfParameterNamed(ClientApiConstants.activationDateParamName);
                changes.put(ClientApiConstants.activationDateParamName, valueAsInput);
                changes.put(ClientApiConstants.dateFormatParamName, dateFormatAsInput);
                changes.put(ClientApiConstants.localeParamName, localeAsInput);

                clientForUpdate.setActivationDate(command.localDateValueOfParameterNamed(ClientApiConstants.activationDateParamName));
                clientForUpdate.setOfficeJoiningDate(clientForUpdate.getActivationDate());
            }

            if (command.isChangeInLocalDateParameterNamed(ClientApiConstants.dateOfBirthParamName, clientForUpdate.getDateOfBirth())) {
                final String valueAsInput = command.stringValueOfParameterNamed(ClientApiConstants.dateOfBirthParamName);
                changes.put(ClientApiConstants.dateOfBirthParamName, valueAsInput);
                changes.put(ClientApiConstants.dateFormatParamName, dateFormatAsInput);
                changes.put(ClientApiConstants.localeParamName, localeAsInput);

                clientForUpdate.setDateOfBirth(command.localDateValueOfParameterNamed(ClientApiConstants.dateOfBirthParamName));
            }

            if (command.isChangeInLocalDateParameterNamed(ClientApiConstants.submittedOnDateParamName,
                    clientForUpdate.getSubmittedOnDate())) {
                final String valueAsInput = command.stringValueOfParameterNamed(ClientApiConstants.submittedOnDateParamName);
                changes.put(ClientApiConstants.submittedOnDateParamName, valueAsInput);
                changes.put(ClientApiConstants.dateFormatParamName, dateFormatAsInput);
                changes.put(ClientApiConstants.localeParamName, localeAsInput);

                clientForUpdate.setSubmittedOnDate(command.localDateValueOfParameterNamed(ClientApiConstants.submittedOnDateParamName));
            }

            fromApiJsonDeserializer.validateUpdate(clientForUpdate.getSubmittedOnDate(), clientForUpdate.getActivationDate(),
                    clientForUpdate.getReopenedDate(), clientForUpdate.getOffice());

            clientForUpdate.deriveDisplayName();

            if (changes.containsKey(ClientApiConstants.staffIdParamName)) {

                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.staffIdParamName);
                Staff newStaff = null;
                if (newValue != null) {
                    newStaff = this.staffRepository.findByOfficeHierarchyWithNotFoundDetection(newValue,
                            clientForUpdate.getOffice().getHierarchy());
                }
                clientForUpdate.updateStaff(newStaff);
            }

            if (changes.containsKey(ClientApiConstants.genderIdParamName)) {
                final Integer newValue = resolveGenderEnum(command.longValueOfParameterNamed(ClientApiConstants.genderIdParamName));
                clientForUpdate.updateGender(newValue);
                if (clientForUpdate.titleId() != null) {
                    this.clientTitleWritePlatformService.validateTitleForGender(clientForUpdate.titleId(), newValue);
                }
            }

            if (changes.containsKey(ClientApiConstants.titleIdParamName)) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.titleIdParamName);
                this.clientTitleWritePlatformService.validateTitleForGender(newValue, clientForUpdate.getGenderEnum());
                clientForUpdate.updateTitle(newValue);
            }

            if (changes.containsKey(ClientApiConstants.nationalityCountryIdParamName)) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.nationalityCountryIdParamName);
                CodeValue nationality = null;
                if (newValue != null) {
                    nationality = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.COUNTRY,
                            newValue);
                }
                clientForUpdate.updateNationality(nationality);
            }

            if (changes.containsKey(ClientApiConstants.customerRiskProfileIdParamName)) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.customerRiskProfileIdParamName);
                CodeValue customerRiskProfile = null;
                if (newValue != null) {
                    customerRiskProfile = this.codeValueRepository
                            .findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CUSTOMER_RISK_PROFILE, newValue);
                }
                clientForUpdate.updateCustomerRiskProfile(customerRiskProfile);
            }

            if (changes.containsKey(ClientApiConstants.maritalStatusIdParamName)) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.maritalStatusIdParamName);
                CodeValue maritalStatus = null;
                if (newValue != null) {
                    maritalStatus = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.MARITAL_STATUS,
                            newValue);
                }
                clientForUpdate.updateMaritalStatus(maritalStatus);
            }

            if (changes.containsKey(ClientApiConstants.savingsProductIdParamName)) {
                if (clientForUpdate.isActive()) {
                    throw new ClientActiveForUpdateException(clientId, ClientApiConstants.savingsProductIdParamName);
                }
                final Long savingsProductId = command.longValueOfParameterNamed(ClientApiConstants.savingsProductIdParamName);
                if (savingsProductId != null) {
                    this.clientSavingsReadService.validateSavingsProductExists(savingsProductId);
                }
                clientForUpdate.updateSavingsProduct(savingsProductId);
            }

            if (changes.containsKey(ClientApiConstants.clientTypeIdParamName)) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.clientTypeIdParamName);
                CodeValue newCodeVal = null;
                if (newValue != null) {
                    newCodeVal = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CLIENT_TYPE,
                            newValue);
                }
                clientForUpdate.updateClientType(newCodeVal);
            }

            if (changes.containsKey(ClientApiConstants.clientClassificationIdParamName)) {
                final Long newValue = command.longValueOfParameterNamed(ClientApiConstants.clientClassificationIdParamName);
                CodeValue newCodeVal = null;
                if (newValue != null) {
                    newCodeVal = this.codeValueRepository
                            .findOneByCodeNameAndIdWithNotFoundDetection(ClientApiConstants.CLIENT_CLASSIFICATION, newValue);
                }
                clientForUpdate.updateClientClassification(newCodeVal);
            }

            if (!changes.isEmpty()) {
                this.clientRepository.saveAndFlush(clientForUpdate);
            }

            // Micropay: details that are left out or null mean no change to them (upstream fails on both)
            final JsonElement clientNonPersonElement = command.jsonElement(ClientApiConstants.clientNonPersonDetailsParamName);
            final ClientNonPerson clientNonPersonForUpdate = this.clientNonPersonRepository.findOneByClientId(clientId);
            if (clientNonPersonForUpdate != null) {
                if (clientNonPersonElement != null && clientNonPersonElement.isJsonObject()) {
                    final Map<String, Object> clientNonPersonChanges = clientNonPersonForUpdate
                            .update(JsonCommand.fromExistingCommand(command, clientNonPersonElement));

                    if (clientNonPersonChanges.containsKey(ClientApiConstants.constitutionIdParamName)) {

                        final Long newValue = this.fromApiJsonHelper.extractLongNamed(ClientApiConstants.constitutionIdParamName,
                                clientNonPersonElement);
                        CodeValue constitution = null;
                        if (newValue != null) {
                            constitution = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(
                                    ClientApiConstants.CLIENT_NON_PERSON_CONSTITUTION, newValue);
                        }
                        clientNonPersonForUpdate.updateConstitution(constitution);
                    }

                    if (clientNonPersonChanges.containsKey(ClientApiConstants.mainBusinessLineIdParamName)) {

                        final Long newValue = this.fromApiJsonHelper.extractLongNamed(ClientApiConstants.mainBusinessLineIdParamName,
                                clientNonPersonElement);
                        CodeValue mainBusinessLine = null;
                        if (newValue != null) {
                            mainBusinessLine = this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(
                                    ClientApiConstants.CLIENT_NON_PERSON_MAIN_BUSINESS_LINE, newValue);
                        }
                        clientNonPersonForUpdate.updateMainBusinessLine(mainBusinessLine);
                    }

                    if (!clientNonPersonChanges.isEmpty()) {
                        this.clientNonPersonRepository.saveAndFlush(clientNonPersonForUpdate);
                    }

                    changes.putAll(clientNonPersonChanges);
                }
            } else {
                final Integer legalFormValue = clientForUpdate.getLegalForm();
                boolean isEntity = false;
                if (legalFormValue != null) {
                    final LegalForm legalForm = LegalForm.fromInt(legalFormValue);
                    if (legalForm != null) {
                        isEntity = legalForm.isEntity();
                    }
                }
                if (isEntity) {
                    extractAndCreateClientNonPerson(clientForUpdate, command);
                }
            }
            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityExternalId(clientForUpdate.getExternalId()) //
                    .withOfficeId(clientForUpdate.officeId()) //
                    .withClientId(clientId) //
                    .withEntityId(clientId) //
                    .with(changes) //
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

    /*
     * Guaranteed to throw an exception no matter what the data integrity issue is. Upstream's
     * ClientDataIntegrityIssueHandler plus Micropay's duplicate tax identification number.
     */
    private static void handleDataIntegrityIssues(final JsonCommand command, final Throwable realCause, final Exception dve) {
        if (realCause.getMessage().contains("external_id")) {
            final String externalId = command.stringValueOfParameterNamed("externalId");
            throw new PlatformDataIntegrityException("error.msg.client.duplicate.externalId",
                    "Client with externalId `" + externalId + "` already exists", "externalId", externalId);
        } else if (realCause.getMessage().contains("account_no")) {
            final String accountNo = command.stringValueOfParameterNamed("accountNo");
            throw new PlatformDataIntegrityException("error.msg.client.duplicate.accountNo",
                    "Client with accountNo `" + accountNo + "` already exists", "accountNo", accountNo);
        } else if (realCause.getMessage().contains("mobile_no")) {
            final String mobileNo = command.stringValueOfParameterNamed("mobileNo");
            throw new PlatformDataIntegrityException("error.msg.client.duplicate.mobileNo",
                    "Client with mobileNo `" + mobileNo + "` already exists", "mobileNo", mobileNo);
        } else if (realCause.getMessage().contains("tax_identification_number")) {
            final String taxIdentificationNumber = command.stringValueOfParameterNamed(ClientApiConstants.taxIdentificationNumberParamName);
            throw new PlatformDataIntegrityException("error.msg.client.duplicate.taxIdentificationNumber",
                    "Client with taxIdentificationNumber `" + taxIdentificationNumber + "` already exists", "taxIdentificationNumber",
                    taxIdentificationNumber);
        }

        log.error("Error occurred.", dve);
        throw ErrorHandler.getMappable(dve, "error.msg.client.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource: " + realCause.getMessage());
    }

    void validateCustomerClassReadinessForActivation(final Client client) {
        this.customerClassClientValidationService
                .validateReadinessForActivation(findCustomerClassWithNotFoundDetection(client.getCustomerClassId()), client);
    }

    private CustomerClass findCustomerClassWithNotFoundDetection(final Long customerClassId) {
        return this.customerClassRepository.findById(customerClassId)
                .orElseThrow(() -> new CustomerClassNotFoundException(customerClassId));
    }

    private void validateSubIndustryExists(final Long subIndustryId) {
        if (!this.subIndustryRepository.existsById(subIndustryId)) {
            final List<ApiParameterError> errors = new ArrayList<>();
            new DataValidatorBuilder(errors).resource("client").parameter(ClientApiConstants.subIndustryIdParamName).value(subIndustryId)
                    .failWithCode("not.found");
            throw new PlatformApiDataValidationException(errors);
        }
    }

    private void validateCustomerClassAssignment(final Long customerClassId, final Client client) {
        this.customerClassClientValidationService.validateAssignment(findCustomerClassWithNotFoundDetection(customerClassId), client);
    }

    /** Micropay keeps gender as a fixed list (Gender), not a code value. */
    private static Integer resolveGenderEnum(final Long genderId) {
        if (genderId == null) {
            return null;
        }
        final Integer genderEnum = genderId.intValue();
        if (Gender.fromInt(genderEnum) == null) {
            throw new PlatformApiDataValidationException(List.of(ApiParameterError.parameterError("validation.msg.client.genderId.invalid",
                    "Gender must be Male or Female.", ClientApiConstants.genderIdParamName, genderId)));
        }
        return genderEnum;
    }
}
