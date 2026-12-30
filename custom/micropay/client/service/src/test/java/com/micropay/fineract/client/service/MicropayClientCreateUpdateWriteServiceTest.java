/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import com.micropay.fineract.client.industry.service.ProhibitedIndustryRule;
import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.CommandProcessingService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberManualEntryValidator;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.validator.PhoneNumberValidationService;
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
import org.apache.fineract.portfolio.client.contract.ClientDatatableChecksReadService;
import org.apache.fineract.portfolio.client.contract.ClientNoteWriteService;
import org.apache.fineract.portfolio.client.contract.ClientSavingsReadService;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientNonPerson;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.apache.fineract.portfolio.client.exception.ClientActiveForUpdateException;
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
import org.apache.fineract.portfolio.customerclass.service.CustomerClassClientValidationService;
import org.apache.fineract.portfolio.group.domain.Group;
import org.apache.fineract.portfolio.group.domain.GroupRepository;
import org.apache.fineract.portfolio.group.exception.GroupNotFoundException;
import org.apache.fineract.portfolio.subindustry.domain.SubIndustryRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;

/**
 * Micropay's changes to creating and updating a client, as listed on {@link MicropayClientCreateUpdateWriteService}: a
 * new client starts as a draft; a client created active goes through the submit and activate permissions and the
 * activation checks; Micropay's customer fields; gender as a fixed list; the duplicate tax number. The request is a
 * real {@link JsonCommand} and the client a real {@link Client}; everything the service calls is mocked. Upstream's
 * behaviour is left to upstream's tests.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MicropayClientCreateUpdateWriteServiceTest {

    private static final long CLIENT_ID = 21L;
    private static final long OFFICE_ID = 1L;
    private static final String BASE = "\"officeId\":1,\"legalFormId\":1,\"firstname\":\"Jane\",\"lastname\":\"Doe\","
            + "\"accountNo\":\"000000021\",\"locale\":\"en\",\"dateFormat\":\"yyyy-MM-dd\"";

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private ClientRepositoryWrapper clientRepository;
    @Mock
    private ClientNonPersonRepositoryWrapper clientNonPersonRepository;
    @Mock
    private OfficeRepositoryWrapper officeRepository;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;
    @Mock
    private CommandProcessingService commandProcessingService;
    @Mock
    private ConfigurationDomainService configuration;
    @Mock
    private MicropayAddressDomainServiceImpl addressService;
    @Mock
    private ClientFamilyMembersWritePlatformService familyMembers;
    @Mock
    private ClientIncomeSourcesWritePlatformService incomeSources;
    @Mock
    private ClientComplianceProfileWritePlatformService complianceProfile;
    @Mock
    private MicropayClientIdentifierWriteServiceImpl identifiers;
    @Mock
    private ClientIdentifierValidationService identifierValidation;
    @Mock
    private BusinessEventNotifierService events;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private ClientActivationHelper activationHelper;
    @Mock
    private CustomerClassRepository customerClassRepository;
    @Mock
    private CustomerClassClientValidationService customerClassValidation;
    @Mock
    private ClientTitleWritePlatformService titles;
    @Mock
    private ClientContactValidationService contactValidation;
    @Mock
    private ClientContactWritePlatformService contacts;
    @Mock
    private SubIndustryRepository subIndustryRepository;
    @Mock
    private ProhibitedIndustryRule industryRule;

    @Mock
    private GroupRepository groupRepository;
    @Mock
    private StaffRepositoryWrapper staffRepository;
    @Mock
    private ClientSavingsReadService savingsReads;
    @Mock
    private ClientDataValidator validator;

    private final FromJsonHelper jsonHelper = new FromJsonHelper();
    private MicropayClientCreateUpdateWriteService service;
    private AppUser user;
    private Office office;
    /** The client the create request saved (as the repository received it). */
    private Client saved;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 23))));

        this.service = new MicropayClientCreateUpdateWriteService(this.context, this.clientRepository, this.clientNonPersonRepository,
                mock(ClientDeleteAssociatedDataValidator.class), this.officeRepository, mock(ClientNoteWriteService.class),
                this.groupRepository, this.validator, mock(AccountNumberGeneratorService.class), this.staffRepository,
                this.codeValueRepository, this.savingsReads, this.commandProcessingService, this.configuration,
                mock(AccountNumberFormatRepositoryWrapper.class), mock(AccountNumberManualEntryValidator.class), this.jsonHelper,
                this.addressService, this.familyMembers, this.incomeSources, this.complianceProfile, this.identifiers,
                this.identifierValidation, this.events, mock(EntityDatatableChecksWritePlatformService.class), this.externalIdFactory,
                this.activationHelper, this.customerClassRepository, this.customerClassValidation, this.titles, this.contactValidation,
                this.contacts, this.subIndustryRepository, this.industryRule);

        this.user = mock(AppUser.class);
        when(this.context.authenticatedUser()).thenReturn(this.user);
        this.office = mock(Office.class);
        when(this.office.getId()).thenReturn(OFFICE_ID);
        when(this.office.getHierarchy()).thenReturn(".");
        when(this.officeRepository.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        when(this.externalIdFactory.createFromCommand(any(), anyString())).thenReturn(ExternalId.empty());
        when(this.activationHelper.openSavingsAccount(any(), any())).thenReturn(CommandProcessingResult.empty());
        when(this.subIndustryRepository.existsById(anyLong())).thenReturn(true);
        doAnswer(a -> {
            final Client client = a.getArgument(0);
            if (client.getId() == null) {
                client.setId(CLIENT_ID);
            }
            this.saved = client;
            return null;
        }).when(this.clientRepository).saveAndFlush(any());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private JsonCommand command(final String fields) {
        final String json = "{" + BASE + (fields.isEmpty() ? "" : "," + fields) + "}";
        return JsonCommand.from(json, JsonParser.parseString(json), this.jsonHelper, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    private CodeValue codeValue(final String code, final long id) {
        final CodeValue value = mock(CodeValue.class);
        when(value.getId()).thenReturn(id);
        when(this.codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(code, id)).thenReturn(value);
        return value;
    }

    private CustomerClass customerClass(final long id) {
        final CustomerClass customerClass = mock(CustomerClass.class);
        when(this.customerClassRepository.findById(id)).thenReturn(Optional.of(customerClass));
        return customerClass;
    }

    private static String code(final PlatformApiDataValidationException refused) {
        return refused.getErrors().get(0).getUserMessageGlobalisationCode();
    }

    // ---- create: draft or active

    @Test
    void newClientStartsAsADraft() {
        final CommandProcessingResult result = this.service.createClient(command(""));

        assertThat(this.saved.getStatus()).isEqualTo(ClientStatus.DRAFT.getValue());
        assertThat(this.saved.isActive()).isFalse();
        assertThat(result.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(result.isRollbackTransaction()).isFalse();
        verifyNoInteractions(this.commandProcessingService, this.contactValidation);
        verify(this.identifierValidation, never()).validateAtLeastOneIdentifierForPersonClient(any(), any());
        verify(this.events).notifyPostBusinessEvent(any(ClientCreateBusinessEvent.class));
        verify(this.events, never()).notifyPostBusinessEvent(any(ClientActivateBusinessEvent.class));
    }

    @Test
    void clientCreatedActiveNeedsTheSubmitAndActivatePermissions() {
        when(this.commandProcessingService.validateRollbackCommand(any(), eq(this.user))).thenReturn(false);

        this.service.createClient(command("\"active\":true,\"activationDate\":\"2026-12-20\""));

        assertThat(this.saved.isActive()).isTrue();
        final ArgumentCaptor<CommandWrapper> checked = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(this.commandProcessingService, times(2)).validateRollbackCommand(checked.capture(), eq(this.user));
        assertThat(checked.getAllValues()).extracting(CommandWrapper::getEntityName).containsOnly("CLIENT");
        assertThat(checked.getAllValues()).extracting(CommandWrapper::getActionName).containsExactly("SUBMIT", "ACTIVATE");
        verify(this.events).notifyPostBusinessEvent(any(ClientActivateBusinessEvent.class));
    }

    @Test
    void makerCheckerOnTheSubmitStepRollsTheActiveCreateBack() {
        when(this.commandProcessingService.validateRollbackCommand(any(), eq(this.user))).thenAnswer(
                a -> "SUBMIT".equals(a.<CommandWrapper>getArgument(0).getActionName()));

        final CommandProcessingResult result = this.service.createClient(command("\"active\":true,\"activationDate\":\"2026-12-20\""));

        assertThat(result.isRollbackTransaction()).isTrue();
    }

    @Test
    void makerCheckerOnTheActivateStepRollsTheActiveCreateBack() {
        when(this.commandProcessingService.validateRollbackCommand(any(), eq(this.user))).thenAnswer(
                a -> "ACTIVATE".equals(a.<CommandWrapper>getArgument(0).getActionName()));

        final CommandProcessingResult result = this.service.createClient(command("\"active\":true,\"activationDate\":\"2026-12-20\""));

        assertThat(result.isRollbackTransaction()).isTrue();
    }

    @Test
    void clientCreatedActiveIsCheckedForContactsAndIdentifiersAfterTheyAreSaved() {
        final JsonCommand command = command("\"active\":true,\"activationDate\":\"2026-12-20\","
                + "\"contacts\":[{\"contactValue\":\"0772123456\"}],\"clientIdentifiers\":[{\"documentTypeId\":40}]");

        this.service.createClient(command);

        final InOrder order = inOrder(this.contacts, this.identifiers, this.contactValidation, this.identifierValidation);
        order.verify(this.contacts).addClientContacts(this.saved, command);
        order.verify(this.identifiers).addClientIdentifiers(this.saved, command);
        order.verify(this.contactValidation).validateMandatoryContactsForClient(CLIENT_ID);
        order.verify(this.identifierValidation).validateAtLeastOneIdentifierForPersonClient(CLIENT_ID, LegalForm.PERSON.getValue());
    }

    @Test
    void clientCreatedActiveWithoutTheRequiredContactsIsRefused() {
        doThrow(new PlatformApiDataValidationException("validation.msg.client.contacts.required", "Contacts required", List.of()))
                .when(this.contactValidation).validateMandatoryContactsForClient(CLIENT_ID);

        assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.createClient(command("\"active\":true,\"activationDate\":\"2026-12-20\"")));

        verify(this.events, never()).notifyPostBusinessEvent(any());
    }

    @Test
    void customerClassOfAClientCreatedActiveMustBeReady() {
        final var silver = customerClass(3L);

        this.service.createClient(command("\"active\":true,\"activationDate\":\"2026-12-20\",\"customerClassId\":3"));

        final InOrder order = inOrder(this.customerClassValidation);
        order.verify(this.customerClassValidation).validateAssignment(silver, this.saved);
        order.verify(this.customerClassValidation).validateReadinessForActivation(silver, this.saved);
    }

    @Test
    void customerClassOfADraftIsAssignedButNotCheckedForReadiness() {
        final var silver = customerClass(3L);

        this.service.createClient(command("\"customerClassId\":3"));

        assertThat(this.saved.getCustomerClassId()).isEqualTo(3L);
        verify(this.customerClassValidation).validateAssignment(silver, this.saved);
        verify(this.customerClassValidation, never()).validateReadinessForActivation(any(), any());
    }

    @Test
    void unknownCustomerClassIsRefused() {
        when(this.customerClassRepository.findById(3L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> this.service.createClient(command("\"customerClassId\":3")));

        verify(this.events, never()).notifyPostBusinessEvent(any());
    }

    // ---- create: Micropay's customer fields

    @Test
    void micropaysCustomerFieldsAreSavedTrimmed() {
        final CodeValue uganda = codeValue(ClientApiConstants.COUNTRY, 60L);
        final CodeValue low = codeValue(ClientApiConstants.CUSTOMER_RISK_PROFILE, 61L);
        final CodeValue married = codeValue(ClientApiConstants.MARITAL_STATUS, 62L);

        this.service.createClient(command("\"taxIdentificationNumber\":\" 1000123456 \",\"alternativeMobileNo\":\" 0701000000 \","
                + "\"alternativeEmailAddress\":\" jane@example.com \",\"subIndustryId\":7,\"genderId\":2,\"titleId\":5,"
                + "\"nationalityCountryId\":60,\"customerRiskProfileId\":61,\"maritalStatusId\":62"));

        assertThat(this.saved.getTaxIdentificationNumber()).isEqualTo("1000123456");
        assertThat(this.saved.getAlternativeMobileNo()).isEqualTo("0701000000");
        assertThat(this.saved.getAlternativeEmailAddress()).isEqualTo("jane@example.com");
        assertThat(this.saved.getSubIndustryId()).isEqualTo(7L);
        assertThat(this.saved.getGenderEnum()).isEqualTo(2);
        assertThat(this.saved.titleId()).isEqualTo(5L);
        assertThat(this.saved.nationalityCountryId()).isEqualTo(uganda.getId());
        assertThat(this.saved.customerRiskProfileId()).isEqualTo(low.getId());
        assertThat(this.saved.maritalStatusId()).isEqualTo(married.getId());
        verify(this.titles).validateTitleForGender(5L, 2);
    }

    @Test
    void blankOptionalContactsAreNotSaved() {
        this.service.createClient(command("\"taxIdentificationNumber\":\"  \",\"alternativeMobileNo\":\"\""));

        assertThat(this.saved.getTaxIdentificationNumber()).isNull();
        assertThat(this.saved.getAlternativeMobileNo()).isNull();
    }

    @Test
    void unknownSubIndustryIsRefused() {
        when(this.subIndustryRepository.existsById(7L)).thenReturn(false);

        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.createClient(command("\"subIndustryId\":7")));

        assertThat(code(refused)).isEqualTo("validation.msg.client.subIndustryId.not.found");
        verify(this.clientRepository, never()).saveAndFlush(any());
    }

    @Test
    void genderIsAFixedListNotACodeValue() {
        this.service.createClient(command("\"genderId\":1"));

        assertThat(this.saved.getGenderEnum()).isEqualTo(1);
        verify(this.codeValueRepository, never()).findOneByCodeNameAndIdWithNotFoundDetection(eq(ClientApiConstants.GENDER), anyLong());
    }

    @Test
    void genderOutsideTheListIsRefused() {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> this.service.createClient(command("\"genderId\":17")));

        assertThat(code(refused)).isEqualTo("validation.msg.client.genderId.invalid");
        verify(this.clientRepository, never()).saveAndFlush(any());
    }

    @Test
    void titleThatDoesNotFitTheGenderIsRefused() {
        doThrow(new PlatformApiDataValidationException("validation.msg.client.titleId.gender.mismatch", "Mr is for men", List.of()))
                .when(this.titles).validateTitleForGender(5L, 2);

        assertThrows(PlatformApiDataValidationException.class, () -> this.service.createClient(command("\"genderId\":2,\"titleId\":5")));

        verify(this.clientRepository, never()).saveAndFlush(any());
    }

    @Test
    void detailsSentWithTheClientAreSavedForIt() {
        when(this.configuration.isAddressEnabled()).thenReturn(true);
        final JsonCommand command = command("\"address\":[{\"street\":\"Plot 1\"}],\"incomeSources\":[{\"amount\":100}],"
                + "\"complianceProfile\":{\"pep\":false}");

        this.service.createClient(command);

        verify(this.addressService).addClientAddresses(this.saved, command);
        verify(this.incomeSources).addClientIncomeSources(this.saved, command);
        verify(this.complianceProfile).saveComplianceProfile(this.saved, command);
        verify(this.contacts, never()).addClientContacts(any(), any());
        verify(this.identifiers, never()).addClientIdentifiers(any(), any());
    }

    @Test
    void addressesAreIgnoredWhenAddressesAreDisabled() {
        this.service.createClient(command("\"address\":[{\"street\":\"Plot 1\"}]"));

        verifyNoInteractions(this.addressService);
    }

    @Test
    void duplicateTaxNumberIsReportedAsSuch() {
        doThrow(new DataIntegrityViolationException(
                "duplicate key value violates unique constraint \"m_client_tax_identification_number_key\"")).when(this.clientRepository)
                .saveAndFlush(any());

        final PlatformDataIntegrityException refused = assertThrows(PlatformDataIntegrityException.class,
                () -> this.service.createClient(command("\"taxIdentificationNumber\":\"1000123456\"")));

        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.client.duplicate.taxIdentificationNumber");
        assertThat(refused.getParameterName()).isEqualTo("taxIdentificationNumber");
        assertThat(refused.getDefaultUserMessage()).contains("1000123456");
    }

    // ---- update

    /** A saved client: Jane Doe, female, in office 1. */
    private Client existing(final ClientStatus status) {
        final Client client = Client.instance(this.user, status, this.office, null, "000000021", "Jane", null, "Doe", null,
                status == ClientStatus.ACTIVE ? LocalDate.of(2026, 1, 5) : null, null, ExternalId.empty(), null, null, null,
                LocalDate.of(2026, 1, 5), null, null, null, 2, null, null, LegalForm.PERSON.getValue(), false);
        client.setId(CLIENT_ID);
        when(this.clientRepository.findOneWithNotFoundDetection(CLIENT_ID)).thenReturn(client);
        return client;
    }

    private CommandProcessingResult update(final String fields) {
        final String json = "{" + fields + "}";
        return this.service.updateClient(CLIENT_ID, JsonCommand.from(json, JsonParser.parseString(json), this.jsonHelper, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null));
    }

    @Test
    void customerFieldsAreChangedAndReported() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setTaxIdentificationNumber("1000123456");

        final CommandProcessingResult result = update(
                "\"taxIdentificationNumber\":\"1000999999\",\"alternativeMobileNo\":\"0701000000\",\"alternativeEmailAddress\":\"\"");

        assertThat(client.getTaxIdentificationNumber()).isEqualTo("1000999999");
        assertThat(client.getAlternativeMobileNo()).isEqualTo("0701000000");
        assertThat(result.getChanges()).containsEntry("taxIdentificationNumber", "1000999999").containsEntry("alternativeMobileNo",
                "0701000000");
        verify(this.context).validateAccessRights(".");
        verify(this.clientRepository).saveAndFlush(client);
    }

    @Test
    void emptyValueClearsAField() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setTaxIdentificationNumber("1000123456");

        update("\"taxIdentificationNumber\":\"\"");

        assertThat(client.getTaxIdentificationNumber()).isNull();
    }

    @Test
    void updateWithNoChangesSavesNothing() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setTaxIdentificationNumber("1000123456");

        final CommandProcessingResult result = update("\"taxIdentificationNumber\":\"1000123456\"");

        assertThat(result.getChanges()).isNullOrEmpty();
        verify(this.clientRepository, never()).saveAndFlush(any());
    }

    @Test
    void newSubIndustryMustExistButClearingItIsAllowed() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setSubIndustryId(7L);
        when(this.subIndustryRepository.existsById(8L)).thenReturn(false);

        assertThrows(PlatformApiDataValidationException.class, () -> update("\"subIndustryId\":8"));

        update("\"subIndustryId\":null");
        assertThat(client.getSubIndustryId()).isNull();
        verify(this.subIndustryRepository, never()).existsById(7L);
    }

    @ParameterizedTest
    @CsvSource({ "ACTIVE, true", "TRANSFER_IN_PROGRESS, true", "TRANSFER_ON_HOLD, true", "PENDING, false", "DRAFT, false",
            "CLOSED, false" })
    void onlyACustomerThatStaysActiveIsCheckedForAProhibitedIndustry(final ClientStatus status, final boolean checked) {
        final Client client = existing(status);
        client.setSubIndustryId(7L);
        doThrow(new IllegalStateException("not approved")).when(this.industryRule).requireAllowed(CLIENT_ID, 8L);

        update("\"subIndustryId\":7");
        verifyNoInteractions(this.industryRule);
        if (checked) {
            assertThrows(IllegalStateException.class, () -> update("\"subIndustryId\":8"));
            verify(this.clientRepository, never()).saveAndFlush(any());
        } else {
            update("\"subIndustryId\":8");
            assertThat(client.getSubIndustryId()).isEqualTo(8L);
        }
    }

    @Test
    void onlyACustomerCreatedActiveIsCheckedForAProhibitedIndustry() {
        doThrow(new IllegalStateException("prohibited")).when(this.industryRule).requireAllowedWhenCreatedActive(7L);

        this.service.createClient(command("\"subIndustryId\":7"));
        assertThat(this.saved.getSubIndustryId()).isEqualTo(7L);

        this.saved = null;
        assertThrows(IllegalStateException.class,
                () -> this.service.createClient(command("\"active\":true,\"activationDate\":\"2026-12-20\",\"subIndustryId\":7")));
        assertThat(this.saved).isNull();
    }

    @Test
    void movingToAnotherCustomerClassChecksTheReclassificationAndTheAssignment() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setCustomerClassId(3L);
        final var silver = customerClass(3L);
        final var gold = customerClass(4L);

        update("\"customerClassId\":4");

        final InOrder order = inOrder(this.customerClassValidation);
        order.verify(this.customerClassValidation).validateReclassification(silver, gold);
        order.verify(this.customerClassValidation).validateAssignment(gold, client);
        assertThat(client.getCustomerClassId()).isEqualTo(4L);
    }

    @Test
    void firstCustomerClassIsCheckedForAssignmentOnly() {
        final Client client = existing(ClientStatus.ACTIVE);
        final var silver = customerClass(3L);

        update("\"customerClassId\":3");

        verify(this.customerClassValidation, never()).validateReclassification(any(), any());
        verify(this.customerClassValidation).validateAssignment(silver, client);
    }

    @Test
    void refusedReclassificationLeavesTheClassAlone() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setCustomerClassId(3L);
        final var silver = customerClass(3L);
        final var gold = customerClass(4L);
        doThrow(new PlatformApiDataValidationException("validation.msg.client.customerClass.downgrade", "Not allowed", List.of()))
                .when(this.customerClassValidation).validateReclassification(silver, gold);

        assertThrows(PlatformApiDataValidationException.class, () -> update("\"customerClassId\":4"));

        assertThat(client.getCustomerClassId()).isEqualTo(3L);
        verify(this.clientRepository, never()).saveAndFlush(any());
    }

    @Test
    void genderChangeIsCheckedAgainstTheClientsTitle() {
        final Client client = existing(ClientStatus.ACTIVE);
        client.updateTitle(5L);

        update("\"genderId\":1");

        assertThat(client.getGenderEnum()).isEqualTo(1);
        verify(this.titles).validateTitleForGender(5L, 1);
    }

    @Test
    void genderChangeOutsideTheListIsRefused() {
        existing(ClientStatus.ACTIVE);

        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class,
                () -> update("\"genderId\":0"));

        assertThat(code(refused)).isEqualTo("validation.msg.client.genderId.invalid");
    }

    @Test
    void titleChangeIsCheckedAgainstTheClientsGender() {
        final Client client = existing(ClientStatus.ACTIVE);

        update("\"titleId\":6");

        verify(this.titles).validateTitleForGender(6L, 2);
        assertThat(client.titleId()).isEqualTo(6L);
    }

    @Test
    void codeValueFieldsAreLookedUpAndCanBeCleared() {
        final Client client = existing(ClientStatus.ACTIVE);
        final CodeValue uganda = codeValue(ClientApiConstants.COUNTRY, 60L);
        client.updateMaritalStatus(codeValue(ClientApiConstants.MARITAL_STATUS, 62L));

        final CommandProcessingResult result = update("\"nationalityCountryId\":60,\"maritalStatusId\":null");

        assertThat(client.nationalityCountryId()).isEqualTo(uganda.getId());
        assertThat(client.maritalStatusId()).isNull();
        assertThat(result.getChanges()).containsKeys("nationalityCountryId", "maritalStatusId");
    }

    @Test
    void duplicateTaxNumberOnUpdateIsReportedAsSuch() {
        existing(ClientStatus.ACTIVE);
        doThrow(new DataIntegrityViolationException(
                "duplicate key value violates unique constraint \"m_client_tax_identification_number_key\"")).when(this.clientRepository)
                .saveAndFlush(any());

        final PlatformDataIntegrityException refused = assertThrows(PlatformDataIntegrityException.class,
                () -> update("\"taxIdentificationNumber\":\"1000123456\""));

        assertThat(refused.getGlobalisationMessageCode()).isEqualTo("error.msg.client.duplicate.taxIdentificationNumber");
    }

    // ---- the rest of the standard fields

    private Staff staff(final long id) {
        final Staff officer = mock(Staff.class);
        when(officer.getId()).thenReturn(id);
        when(this.staffRepository.findByOfficeHierarchyWithNotFoundDetection(id, ".")).thenReturn(officer);
        return officer;
    }

    @Test
    void newClientTakesItsGroupStaffTypeAndClassification() {
        final Group group = mock(Group.class);
        when(this.groupRepository.findById(8L)).thenReturn(Optional.of(group));
        final Staff officer = staff(9L);
        codeValue(ClientApiConstants.CLIENT_TYPE, 31L);
        codeValue(ClientApiConstants.CLIENT_CLASSIFICATION, 32L);

        final CommandProcessingResult result = this.service.createClient(command("\"groupId\":8,\"staffId\":9,\"clientTypeId\":31,"
                + "\"clientClassificationId\":32,\"savingsProductId\":33,\"submittedOnDate\":\"2026-12-22\",\"active\":true,"
                + "\"activationDate\":\"2026-12-20\",\"familyMembers\":[{}],\"datatables\":[{}]"));

        assertThat(result.getGroupId()).isEqualTo(8L);
        assertThat(this.saved.getStaff()).isSameAs(officer);
        assertThat(this.saved.clientTypeId()).isEqualTo(31L);
        assertThat(this.saved.clientClassificationId()).isEqualTo(32L);
        assertThat(this.saved.savingsProductId()).isEqualTo(33L);
        assertThat(this.saved.getSubmittedOnDate()).as("never after the activation").isEqualTo(LocalDate.of(2026, 12, 20));
        verify(this.savingsReads).validateSavingsProductExists(33L);
        verify(this.familyMembers).addClientFamilyMember(eq(this.saved), any());
        when(this.groupRepository.findById(8L)).thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class, () -> this.service.createClient(command("\"groupId\":8")));
    }

    @Test
    void standardFieldsAreChangedAndReported() {
        final Client client = existing(ClientStatus.DRAFT);
        final Staff officer = staff(9L);
        codeValue(ClientApiConstants.CLIENT_TYPE, 31L);
        codeValue(ClientApiConstants.CLIENT_CLASSIFICATION, 32L);
        codeValue(ClientApiConstants.CUSTOMER_RISK_PROFILE, 61L);
        when(this.externalIdFactory.createFromCommand(any(), anyString())).thenReturn(new ExternalId("X-1"));

        final Map<String, Object> changes = update("\"accountNo\":\"77\",\"externalId\":\"X-1\",\"mobileNo\":\"0772\","
                + "\"emailAddress\":\"a@b.c\",\"alternativeMobileNo\":\"0701\",\"alternativeEmailAddress\":\"d@e.f\","
                + "\"firstname\":\"Joan\",\"middlename\":\"M\",\"lastname\":\"Roe\",\"staffId\":9,\"savingsProductId\":33,"
                + "\"clientTypeId\":31,\"clientClassificationId\":32,\"customerRiskProfileId\":61,\"dateOfBirth\":\"1990-02-03\","
                + "\"submittedOnDate\":\"2026-01-04\",\"activationDate\":\"2026-01-06\",\"locale\":\"en\","
                + "\"dateFormat\":\"yyyy-MM-dd\"").getChanges();

        assertThat(changes.keySet()).contains("accountNo", "externalId", "mobileNo", "emailAddress", "alternativeMobileNo",
                "alternativeEmailAddress", "firstname", "middlename", "lastname", "staffId", "savingsProductId", "clientTypeId",
                "clientClassificationId", "customerRiskProfileId", "dateOfBirth", "submittedOnDate", "activationDate");
        assertThat(client.getDisplayName()).isEqualTo("Joan M Roe");
        assertThat(client.getAccountNumber()).isEqualTo("77");
        assertThat(client.getExternalId().getValue()).isEqualTo("X-1");
        assertThat(client.getStaff()).isSameAs(officer);
        assertThat(client.savingsProductId()).isEqualTo(33L);
        assertThat(client.clientTypeId()).isEqualTo(31L);
        assertThat(client.clientClassificationId()).isEqualTo(32L);
        assertThat(client.customerRiskProfileId()).isEqualTo(61L);
        assertThat(client.getDateOfBirth()).isEqualTo(LocalDate.of(1990, 2, 3));
        assertThat(client.getSubmittedOnDate()).isEqualTo(LocalDate.of(2026, 1, 4));
        assertThat(client.getActivationDate()).isEqualTo(client.getOfficeJoiningDate()).isEqualTo(LocalDate.of(2026, 1, 6));

        assertThat(update("\"staffId\":null,\"savingsProductId\":null,\"clientTypeId\":null,\"clientClassificationId\":null,"
                + "\"customerRiskProfileId\":null,\"mobileNo\":\"\"").getChanges()).hasSize(6);
        assertThat(client.getStaff()).isNull();
        assertThat(client.savingsProductId()).isNull();
        assertThat(client.clientTypeId()).isNull();
        assertThat(client.clientClassificationId()).isNull();
        assertThat(client.customerRiskProfileId()).isNull();
        assertThat(client.getMobileNo()).isNull();
    }

    @Test
    void anActiveClientKeepsItsSavingsProduct() {
        existing(ClientStatus.ACTIVE);

        assertThrows(ClientActiveForUpdateException.class, () -> update("\"savingsProductId\":33"));

        verify(this.clientRepository, never()).saveAndFlush(any());
    }

    // ---- organisations

    private static final String COMPANY = "\"locale\":\"en\",\"dateFormat\":\"yyyy-MM-dd\",\"clientNonPersonDetails\":{"
            + "\"incorpNumber\":\"C-1\",\"remarks\":\"r\",\"incorpValidityTillDate\":\"2030-01-01\",\"constitutionId\":71,"
            + "\"mainBusinessLineId\":72,\"locale\":\"en\",\"dateFormat\":\"yyyy-MM-dd\"}";

    @Test
    void anOrganisationIsSavedWithItsDetailsAndTheyCanBeChanged() {
        codeValue(ClientApiConstants.CLIENT_NON_PERSON_CONSTITUTION, 71L);
        codeValue(ClientApiConstants.CLIENT_NON_PERSON_MAIN_BUSINESS_LINE, 72L);
        final String json = "{\"officeId\":1,\"legalFormId\":2,\"fullname\":\"Acme\",\"accountNo\":\"9\"," + COMPANY + "}";
        this.service.createClient(JsonCommand.from(json, JsonParser.parseString(json), this.jsonHelper, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null));

        final ArgumentCaptor<ClientNonPerson> details = ArgumentCaptor.forClass(ClientNonPerson.class);
        verify(this.clientNonPersonRepository).save(details.capture());
        final ClientNonPerson company = details.getValue();
        assertThat(company.getIncorpNumber()).isEqualTo("C-1");
        assertThat(company.constitutionId()).isEqualTo(71L);
        assertThat(company.mainBusinessLineId()).isEqualTo(72L);

        when(this.clientRepository.findOneWithNotFoundDetection(CLIENT_ID)).thenReturn(this.saved);
        when(this.clientNonPersonRepository.findOneByClientId(CLIENT_ID)).thenReturn(company);
        codeValue(ClientApiConstants.CLIENT_NON_PERSON_CONSTITUTION, 73L);
        assertThat(update("\"clientNonPersonDetails\":{\"incorpNumber\":\"C-2\",\"constitutionId\":73,\"mainBusinessLineId\":null}")
                .getChanges()).containsOnlyKeys("incorpNumber", "constitutionId", "mainBusinessLineId");
        assertThat(company.constitutionId()).isEqualTo(73L);
        assertThat(company.mainBusinessLineId()).isNull();
        verify(this.clientNonPersonRepository).saveAndFlush(company);
    }

    @Test
    void detailsMissingFromAnOrganisationAreAddedOnUpdate() {
        codeValue(ClientApiConstants.CLIENT_NON_PERSON_CONSTITUTION, 71L);
        codeValue(ClientApiConstants.CLIENT_NON_PERSON_MAIN_BUSINESS_LINE, 72L);
        final Client client = existing(ClientStatus.ACTIVE);
        client.setLegalForm(LegalForm.ENTITY.getValue());

        update(COMPANY);

        verify(this.clientNonPersonRepository).save(any());
    }

    /** A saved organisation, with the details row {@code company} or, if that is null, without one. */
    private Client existingOrganisation(final ClientNonPerson company) {
        final Client client = existing(ClientStatus.ACTIVE);
        client.setLegalForm(LegalForm.ENTITY.getValue());
        client.setFullname("Acme");
        when(this.clientNonPersonRepository.findOneByClientId(CLIENT_ID)).thenReturn(company);
        return client;
    }

    private ClientNonPerson company() {
        return ClientNonPerson.createNew(null, codeValue(ClientApiConstants.CLIENT_NON_PERSON_CONSTITUTION, 71L),
                codeValue(ClientApiConstants.CLIENT_NON_PERSON_MAIN_BUSINESS_LINE, 72L), "C-1", LocalDate.of(2030, 1, 1), "r");
    }

    /** Checks updates with the real validator, which reads the details before the service does. */
    private void useTheRealValidator() {
        final ClientDataValidator real = new ClientDataValidator(this.jsonHelper, mock(ConfigurationReadPlatformService.class),
                this.identifierValidation, mock(ClientDatatableChecksReadService.class), mock(PhoneNumberValidationService.class));
        doAnswer(a -> {
            real.validateForUpdate(a.getArgument(0));
            return null;
        }).when(this.validator).validateForUpdate(any());
    }

    /** The web app sends only what changed, so details that are left out, null or empty mean no change to them. */
    @ParameterizedTest
    @ValueSource(strings = { "", ",\"clientNonPersonDetails\":null", ",\"clientNonPersonDetails\":{}" })
    void anUpdateWithoutDetailsLeavesTheOrganisationsDetailsAlone(final String details) {
        useTheRealValidator();
        when(this.externalIdFactory.createFromCommand(any(), anyString())).thenReturn(new ExternalId("EXT-9"));
        final ClientNonPerson company = company();

        for (final ClientNonPerson row : Arrays.asList(null, company)) {
            final Client client = existingOrganisation(row);

            assertThat(update("\"externalId\":\"EXT-9\"" + details).getChanges()).containsOnlyKeys("externalId");

            assertThat(client.getExternalId().getValue()).isEqualTo("EXT-9");
            verify(this.clientRepository).saveAndFlush(client);
        }

        assertThat(company.getIncorpNumber()).isEqualTo("C-1");
        assertThat(company.getRemarks()).isEqualTo("r");
        assertThat(company.getIncorpValidityTillLocalDate()).isEqualTo(LocalDate.of(2030, 1, 1));
        assertThat(company.constitutionId()).isEqualTo(71L);
        assertThat(company.mainBusinessLineId()).isEqualTo(72L);
        verify(this.clientNonPersonRepository, never()).saveAndFlush(any());
        verify(this.clientNonPersonRepository, never()).save(any());
    }

    @Test
    void nullDetailsAndNothingElseIsAnUpdateWithoutParameters() {
        useTheRealValidator();
        existingOrganisation(company());

        assertThrows(PlatformApiDataValidationException.class, () -> update("\"clientNonPersonDetails\":null"));
    }

    @Test
    void aNullElsewhereStillClearsItsFieldWhenTheDetailsAreNull() {
        useTheRealValidator();
        final Client client = existingOrganisation(company());
        client.setEmailAddress("a@b.c");

        update("\"emailAddress\":null,\"clientNonPersonDetails\":null");

        assertThat(client.getEmailAddress()).isNull();
    }

    // ---- duplicates, by the constraint names of the PostgreSQL schema

    @ParameterizedTest
    @CsvSource({ "m_client_external_id_key,externalId", "m_client_account_no_key,accountNo", "m_client_mobile_no_key,mobileNo",
            "uq_m_client_tax_identification_number,taxIdentificationNumber" })
    void aDuplicateIsNamed(final String constraint, final String field) {
        final RuntimeException cause = new RuntimeException("duplicate key value violates unique constraint \"" + constraint + "\"");
        for (final RuntimeException thrown : List.of(new DataIntegrityViolationException("x", cause), new JpaSystemException(cause),
                new PersistenceException(new RuntimeException(cause)))) {
            existing(ClientStatus.ACTIVE);
            doThrow(thrown).when(this.clientRepository).saveAndFlush(any());
            assertThat(assertThrows(PlatformDataIntegrityException.class, () -> update("\"" + field + "\":\"5\",\"lastname\":\"Z\""))
                    .getGlobalisationMessageCode()).isEqualTo("error.msg.client.duplicate." + field);
            assertThat(assertThrows(PlatformDataIntegrityException.class, () -> this.service.createClient(command("")))
                    .getGlobalisationMessageCode()).isEqualTo("error.msg.client.duplicate." + field);
        }
    }

    @Test
    void anyOtherDatabaseFaultIsStillAnError() {
        existing(ClientStatus.ACTIVE);
        doThrow(new DataIntegrityViolationException("something else")).when(this.clientRepository).saveAndFlush(any());

        assertThrows(RuntimeException.class, () -> update("\"lastname\":\"Z\""));
    }
}
