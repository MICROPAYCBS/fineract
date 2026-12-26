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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.client.industry.service.ProhibitedIndustryRule;
import org.apache.fineract.commands.service.CommandProcessingService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberManualEntryValidator;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.portfolio.client.contract.ClientNoteWriteService;
import org.apache.fineract.portfolio.client.contract.ClientSavingsReadService;
import org.apache.fineract.portfolio.client.data.ClientDataValidator;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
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
import org.apache.fineract.portfolio.customerclass.domain.CustomerClassRepository;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassClientValidationService;
import org.apache.fineract.portfolio.group.domain.GroupRepository;
import org.apache.fineract.portfolio.subindustry.domain.SubIndustryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MicropayClientCreateUpdateWriteServiceDeleteClientTest {

    private static final Long CLIENT_ID = 25L;

    @Mock
    private ClientRepositoryWrapper clientRepository;
    @Mock
    private ClientNonPersonRepositoryWrapper clientNonPersonRepository;
    @Mock
    private ClientDeleteAssociatedDataValidator clientDeleteAssociatedDataValidator;
    @Mock
    private ClientNoteWriteService clientNoteWriteService;
    @Mock
    private Client client;

    private MicropayClientCreateUpdateWriteService underTest;

    @BeforeEach
    void setUp() {
        underTest = new MicropayClientCreateUpdateWriteService(mock(PlatformSecurityContext.class), clientRepository,
                clientNonPersonRepository, clientDeleteAssociatedDataValidator, mock(OfficeRepositoryWrapper.class), clientNoteWriteService,
                mock(GroupRepository.class), mock(ClientDataValidator.class), mock(AccountNumberGeneratorService.class),
                mock(StaffRepositoryWrapper.class), mock(CodeValueRepositoryWrapper.class), mock(ClientSavingsReadService.class),
                mock(CommandProcessingService.class), mock(ConfigurationDomainService.class),
                mock(AccountNumberFormatRepositoryWrapper.class), mock(AccountNumberManualEntryValidator.class), mock(FromJsonHelper.class),
                mock(MicropayAddressDomainServiceImpl.class), mock(ClientFamilyMembersWritePlatformService.class),
                mock(ClientIncomeSourcesWritePlatformService.class), mock(ClientComplianceProfileWritePlatformService.class),
                mock(MicropayClientIdentifierWriteServiceImpl.class), mock(ClientIdentifierValidationService.class),
                mock(BusinessEventNotifierService.class), mock(EntityDatatableChecksWritePlatformService.class),
                mock(ExternalIdFactory.class), mock(ClientActivationHelper.class), mock(CustomerClassRepository.class),
                mock(CustomerClassClientValidationService.class), mock(ClientTitleWritePlatformService.class),
                mock(ClientContactValidationService.class), mock(ClientContactWritePlatformService.class),
                mock(SubIndustryRepository.class), mock(ProhibitedIndustryRule.class));

        when(clientRepository.findOneWithNotFoundDetection(CLIENT_ID)).thenReturn(client);
        when(client.isDraftOrPending()).thenReturn(true);
        when(client.officeId()).thenReturn(1L);
        when(client.getExternalId()).thenReturn(ExternalId.empty());
        when(clientNonPersonRepository.findOneByClientId(CLIENT_ID)).thenReturn(null);
        doNothing().when(clientDeleteAssociatedDataValidator).validateNoAssociatedData(CLIENT_ID);
    }

    @Test
    void deleteClient_deletesPendingClientWhenNoAssociatedDataExists() {
        underTest.deleteClient(CLIENT_ID);

        verify(clientDeleteAssociatedDataValidator).validateNoAssociatedData(CLIENT_ID);
        verify(clientRepository).delete(client);
        verify(clientRepository).flush();
    }

    @Test
    void deleteClient_throwsWhenClientIsNotDraftOrPending() {
        when(client.isDraftOrPending()).thenReturn(false);

        assertThrows(ClientMustBePendingToBeDeletedException.class, () -> underTest.deleteClient(CLIENT_ID));
    }

    @Test
    void deleteClient_propagatesAssociatedDataValidationFailure() {
        doThrow(new ClientCannotBeDeletedHasAssociatedDataException(CLIENT_ID, AssociatedDataType.ADDRESSES))
                .when(clientDeleteAssociatedDataValidator).validateNoAssociatedData(CLIENT_ID);

        final ClientCannotBeDeletedHasAssociatedDataException exception = assertThrows(
                ClientCannotBeDeletedHasAssociatedDataException.class, () -> underTest.deleteClient(CLIENT_ID));

        assertEquals(AssociatedDataType.ADDRESSES.errorCode(), exception.getGlobalisationMessageCode());
    }

    @Test
    void deleteClient_mapsForeignKeyViolationToAssociatedDataException() {
        final String postgresMessage = "ERROR: update or delete on table \"m_client\" violates RESTRICT setting of foreign key constraint \""
                + AssociatedDataType.CONTACTS.foreignKeyConstraintName() + "\" on table \"m_client_contact\"";
        doThrow(new JpaSystemException(new RuntimeException(postgresMessage))).when(clientRepository).flush();

        final ClientCannotBeDeletedHasAssociatedDataException exception = assertThrows(
                ClientCannotBeDeletedHasAssociatedDataException.class, () -> underTest.deleteClient(CLIENT_ID));

        assertEquals(AssociatedDataType.CONTACTS.errorCode(), exception.getGlobalisationMessageCode());
    }

    @Test
    void deleteClient_mapsUnknownForeignKeyViolationToDataIntegrityException() {
        doThrow(new DataIntegrityViolationException("ERROR: unknown constraint")).when(clientRepository).flush();

        assertThrows(PlatformDataIntegrityException.class, () -> underTest.deleteClient(CLIENT_ID));
    }
}
