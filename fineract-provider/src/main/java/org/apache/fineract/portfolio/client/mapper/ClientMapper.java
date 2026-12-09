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
package org.apache.fineract.portfolio.client.mapper;

import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.core.config.MapstructMapperConfig;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.data.ClientTimelineData;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientEnumerations;
import org.apache.fineract.portfolio.client.domain.Gender;
import org.apache.fineract.useradministration.domain.AppUser;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(config = MapstructMapperConfig.class)
public interface ClientMapper {

    @Mapping(target = "accountNo", source = "accountNumber")
    @Mapping(target = "status", source = "source", qualifiedByName = "clientStatusEnum")
    @Mapping(target = "subStatus", source = "source", qualifiedByName = "clientSubStatusCode")
    @Mapping(target = "officeId", source = "office.id")
    @Mapping(target = "officeName", source = "office.name")
    @Mapping(target = "transferToOfficeId", source = "transferToOffice.id")
    @Mapping(target = "transferToOfficeName", source = "transferToOffice.name")
    @Mapping(target = "externalId", source = "externalId")
    @Mapping(target = "gender", source = "source", qualifiedByName = "clientGenderCode")
    @Mapping(target = "title", source = "source", qualifiedByName = "clientTitleCode")
    @Mapping(target = "nationality", source = "source", qualifiedByName = "clientNationalityCode")
    @Mapping(target = "customerRiskProfile", source = "source", qualifiedByName = "clientCustomerRiskProfileCode")
    @Mapping(target = "maritalStatus", source = "source", qualifiedByName = "clientMaritalStatusCode")
    @Mapping(target = "customerClassId", source = "customerClassId")
    @Mapping(target = "imageId", source = "imageId")
    @Mapping(target = "staffId", source = "staff.id")
    @Mapping(target = "staffName", source = "staff.displayName")
    @Mapping(target = "timeline", source = "source", qualifiedByName = "clientTimelineData")
    @Mapping(target = "savingsProductId", source = "savingsProductId")
    @Mapping(target = "savingsProductName", source = "id")
    @Mapping(target = "savingsAccountId", source = "savingsAccountId")
    @Mapping(target = "clientType", source = "source", qualifiedByName = "clientTypeCode")
    @Mapping(target = "clientClassification", source = "source", qualifiedByName = "clientClassificationCode")
    @Mapping(target = "legalForm", source = "source", qualifiedByName = "clientLegalFormEnum")
    @Mapping(target = "isStaff", source = "source", qualifiedByName = "clientIsStaff")
    @Mapping(target = "imagePresent", ignore = true)
    @Mapping(target = "officeOptions", ignore = true)
    @Mapping(target = "staffOptions", ignore = true)
    @Mapping(target = "narrations", ignore = true)
    @Mapping(target = "savingProductOptions", ignore = true)
    @Mapping(target = "savingAccountOptions", ignore = true)
    @Mapping(target = "genderOptions", ignore = true)
    @Mapping(target = "titleOptions", ignore = true)
    @Mapping(target = "clientTitleOptions", ignore = true)
    @Mapping(target = "nationalityOptions", ignore = true)
    @Mapping(target = "customerRiskProfileOptions", ignore = true)
    @Mapping(target = "maritalStatusOptions", ignore = true)
    @Mapping(target = "customerClass", ignore = true)
    @Mapping(target = "customerClassOptions", ignore = true)
    @Mapping(target = "clientTypeOptions", ignore = true)
    @Mapping(target = "clientClassificationOptions", ignore = true)
    @Mapping(target = "clientNonPersonConstitutionOptions", ignore = true)
    @Mapping(target = "clientNonPersonMainBusinessLineOptions", ignore = true)
    @Mapping(target = "clientLegalFormOptions", ignore = true)
    @Mapping(target = "familyMemberOptions", ignore = true)
    @Mapping(target = "contactTypeOptions", ignore = true)
    @Mapping(target = "clientNonPersonDetails", ignore = true)
    @Mapping(target = "address", ignore = true)
    @Mapping(target = "isAddressEnabled", ignore = true)
    @Mapping(target = "datatables", ignore = true)
    @Mapping(target = "rowIndex", ignore = true)
    @Mapping(target = "dateFormat", ignore = true)
    @Mapping(target = "locale", ignore = true)
    @Mapping(target = "clientTypeId", ignore = true)
    @Mapping(target = "genderId", ignore = true)
    @Mapping(target = "clientClassificationId", ignore = true)
    @Mapping(target = "legalFormId", ignore = true)
    @Mapping(target = "clientCollateralManagements", ignore = true)
    @Mapping(target = "groups", ignore = true)
    ClientData map(Client source);

    @Named("clientTypeCode")
    default CodeValueData clientTypeCode(Client client) {
        final CodeValue code = client.getClientType();
        if (code == null) {
            return null;
        }
        return CodeValueData.instance(code.getId(), code.getLabel());
    }

    @Named("clientClassificationCode")
    default CodeValueData clientClassificationCode(Client client) {
        final CodeValue code = client.getClientClassification();
        if (code == null) {
            return null;
        }
        return CodeValueData.instance(code.getId(), code.getLabel());
    }

    @Named("clientSubStatusCode")
    default CodeValueData clientSubStatusCode(Client client) {
        final CodeValue code = client.getSubStatus();
        if (code == null) {
            return null;
        }
        return CodeValueData.instance(code.getId(), code.getLabel());
    }

    @Named("clientGenderCode")
    default CodeValueData clientGenderCode(Client client) {
        if (client.getGenderEnum() == null) {
            return null;
        }
        final Gender gender = Gender.fromInt(client.getGenderEnum());
        if (gender == null) {
            return null;
        }
        return CodeValueData.instance(gender.getValue().longValue(), gender.getLabel());
    }

    @Named("clientTitleCode")
    default CodeValueData clientTitleCode(Client client) {
        if (client.getTitleId() == null) {
            return null;
        }
        return CodeValueData.instance(client.getTitleId(), null);
    }

    @Named("clientNationalityCode")
    default CodeValueData clientNationalityCode(Client client) {
        final CodeValue code = client.getNationality();
        if (code == null) {
            return null;
        }
        return CodeValueData.instance(code.getId(), code.getLabel());
    }

    @Named("clientCustomerRiskProfileCode")
    default CodeValueData clientCustomerRiskProfileCode(Client client) {
        final CodeValue code = client.getCustomerRiskProfile();
        if (code == null) {
            return null;
        }
        return CodeValueData.instance(code.getId(), code.getLabel());
    }

    @Named("clientMaritalStatusCode")
    default CodeValueData clientMaritalStatusCode(Client client) {
        final CodeValue code = client.getMaritalStatus();
        if (code == null) {
            return null;
        }
        return CodeValueData.instance(code.getId(), code.getLabel());
    }

    @Named("clientLegalFormEnum")
    default EnumOptionData clientLegalFormEnum(Client client) {
        return ClientEnumerations.legalForm(client.getLegalForm());
    }

    @Named("clientStatusEnum")
    default EnumOptionData clientStatusEnum(Client client) {
        return ClientEnumerations.status(client.getStatus());
    }

    @Named("clientTimelineData")
    default ClientTimelineData clientTimelineData(Client client) {
        if (client.isClosed()) {
            final AppUser activatedBy = client.getActivatedBy();
            final AppUser closedBy = client.getClosedBy();
            return new ClientTimelineData(client.getSubmittedOnDate(), null, null, null, client.getActivationDate(),
                    activatedBy != null ? activatedBy.getUsername() : null, activatedBy != null ? activatedBy.getFirstname() : null,
                    activatedBy != null ? activatedBy.getLastname() : null, client.getClosureDate(),
                    closedBy != null ? closedBy.getUsername() : null, closedBy != null ? closedBy.getFirstname() : null,
                    closedBy != null ? closedBy.getLastname() : null);
        } else if (client.isActive()) {
            final AppUser activatedBy = client.getActivatedBy();
            return new ClientTimelineData(client.getSubmittedOnDate(), null, null, null, client.getActivationDate(),
                    activatedBy != null ? activatedBy.getUsername() : null, activatedBy != null ? activatedBy.getFirstname() : null,
                    activatedBy != null ? activatedBy.getLastname() : null, null, null, null, null);
        } else {
            return new ClientTimelineData(client.getSubmittedOnDate(), null, null, null, null, null, null, null, null, null, null, null);
        }
    }

    @Named("clientIsStaff")
    default Boolean clientIsStaff(Client client) {
        return Boolean.valueOf(client.isStaff());
    }

}
