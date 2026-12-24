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
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.portfolio.address.data.AddressData;
import org.apache.fineract.portfolio.address.service.AddressReadPlatformService;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.data.ClientFamilyMembersData;
import org.apache.fineract.portfolio.client.data.ClientTitleData;
import org.apache.fineract.portfolio.client.service.ClientFamilyMembersReadPlatformService;
import org.apache.fineract.portfolio.client.service.ClientTitleReadPlatformService;
import org.apache.fineract.portfolio.client.service.ContactTypeReadPlatformService;
import org.apache.fineract.portfolio.customerclass.data.CustomerClassData;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The options for a new client: whose staff is offered, and Micropay's own lists. */
@ExtendWith(MockitoExtension.class)
class MicropayClientTemplateReadPlatformServiceImplTest {

    private static final long USERS_OFFICE = 2L;
    private static final long OTHER_OFFICE = 3L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private OfficeReadPlatformService offices;
    @Mock
    private StaffReadService staff;
    @Mock
    private CodeValueReadPlatformService codeValues;
    @Mock
    private SavingsProductReadPlatformService savingsProducts;
    @Mock
    private EntityDatatableChecksReadService datatableChecks;
    @Mock
    private AddressReadPlatformService addresses;
    @Mock
    private ClientFamilyMembersReadPlatformService familyMembers;
    @Mock
    private ConfigurationDomainService configuration;
    @Mock
    private CustomerClassReadPlatformService customerClasses;
    @Mock
    private ClientTitleReadPlatformService titles;
    @Mock
    private ContactTypeReadPlatformService contactTypes;

    private MicropayClientTemplateReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        this.service = new MicropayClientTemplateReadPlatformServiceImpl(this.context, this.offices, this.staff, this.codeValues,
                this.savingsProducts, this.datatableChecks, this.addresses, this.familyMembers, this.configuration, this.customerClasses,
                this.titles, this.contactTypes);
        final Office office = mock(Office.class);
        lenient().when(office.getId()).thenReturn(USERS_OFFICE);
        final AppUser user = mock(AppUser.class);
        lenient().when(user.getOffice()).thenReturn(office);
        lenient().when(this.context.authenticatedUser()).thenReturn(user);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void withoutAnOfficeTheUsersOwnIsUsedWithStaffFromTheOfficesAbove() {
        final List<StaffData> officers = List.of(mock(StaffData.class));
        when(this.staff.retrieveAllStaffInOfficeAndItsParentOfficeHierarchy(USERS_OFFICE, false)).thenReturn(officers);

        final ClientData template = this.service.retrieveTemplate(null, false);

        assertThat(template.getOfficeId()).isEqualTo(USERS_OFFICE);
        assertThat(template.getStaffOptions()).isEqualTo(officers);
    }

    @Test
    void staffCanBeLimitedToTheChosenOffice() {
        final List<StaffData> officers = List.of(mock(StaffData.class));
        when(this.staff.retrieveAllStaffForDropdown(OTHER_OFFICE)).thenReturn(officers);

        final ClientData template = this.service.retrieveTemplate(OTHER_OFFICE, true);

        assertThat(template.getOfficeId()).isEqualTo(OTHER_OFFICE);
        assertThat(template.getStaffOptions()).isEqualTo(officers);
    }

    @Test
    void anOfficeWithoutStaffOffersNone() {
        when(this.staff.retrieveAllStaffForDropdown(OTHER_OFFICE)).thenReturn(List.of());

        assertThat(this.service.retrieveTemplate(OTHER_OFFICE, true).getStaffOptions()).isNull();
    }

    @Test
    void addressOptionsAreIncludedOnlyWhenAddressesAreOn() {
        final AddressData options = AddressData.template(List.of(), List.of(), List.of());
        assertThat(this.service.retrieveTemplate(null, false).getIsAddressEnabled()).isFalse();
        verifyNoInteractions(this.addresses);

        when(this.configuration.isAddressEnabled()).thenReturn(true);
        when(this.addresses.retrieveTemplate()).thenReturn(options);

        final ClientData template = this.service.retrieveTemplate(null, false);

        assertThat(template.getIsAddressEnabled()).isTrue();
        assertThat(template.getAddress()).containsExactly(options);
    }

    @Test
    void eachListHoldsTheValuesOfItsOwnCode() {
        lenient().when(this.codeValues.retrieveCodeValuesByCode(anyString()))
                .thenAnswer(call -> List.of(CodeValueData.instance(1L, call.getArgument(0))));
        final ClientTitleData mrs = ClientTitleData.builder().id(4L).titleName("Mrs").build();
        when(this.titles.retrieveActiveForClientDropdown()).thenReturn(List.of(mrs));
        final List<CustomerClassData> classes = List.of(CustomerClassData.builder().id(2L).build());
        when(this.customerClasses.retrieveActiveForClientDropdown()).thenReturn(classes);
        final ClientFamilyMembersData family = ClientFamilyMembersData.builder().build();
        when(this.familyMembers.retrieveTemplate()).thenReturn(family);

        final ClientData template = this.service.retrieveTemplate(null, false);

        assertThat(template.getNationalityOptions()).extracting("name").containsExactly("COUNTRY");
        assertThat(template.getCustomerRiskProfileOptions()).extracting("name").containsExactly("CustomerRiskProfile");
        assertThat(template.getMaritalStatusOptions()).extracting("name").containsExactly("MARITAL STATUS");
        assertThat(template.getClientTypeOptions()).extracting("name").containsExactly("ClientType");
        assertThat(template.getClientClassificationOptions()).extracting("name").containsExactly("ClientClassification");
        assertThat(template.getClientNonPersonConstitutionOptions()).extracting("name").containsExactly("Constitution");
        assertThat(template.getClientNonPersonMainBusinessLineOptions()).extracting("name").containsExactly("Main Business Line");
        assertThat(template.getGenderOptions()).extracting("id").containsExactly(1L, 2L);
        assertThat(template.getTitleOptions()).extracting("id", "name").containsExactly(tuple(4L, "Mrs"));
        assertThat(template.getClientTitleOptions()).containsExactly(mrs);
        assertThat(template.getCustomerClassOptions()).isEqualTo(classes);
        assertThat(template.getFamilyMemberOptions()).isSameAs(family);
        assertThat(template.getClientLegalFormOptions()).isNotEmpty();
        verify(this.contactTypes).retrieveActiveForClientDropdown();
    }
}
