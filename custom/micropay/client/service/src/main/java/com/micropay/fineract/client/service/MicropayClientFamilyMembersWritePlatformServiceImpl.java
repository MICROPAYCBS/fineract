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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.data.FamilyMemberCreateRequest;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembers;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembersRepository;
import org.apache.fineract.portfolio.client.service.ClientFamilyMembersWritePlatformService;
import org.springframework.stereotype.Service;

/**
 * Saves the family members sent with a new client, with the rules of the family member endpoint
 * ({@link FamilyMemberCreateRequest}). Every member is checked before any is saved. A field sent as null counts as left
 * out.
 */
@Service
@RequiredArgsConstructor
public class MicropayClientFamilyMembersWritePlatformServiceImpl implements ClientFamilyMembersWritePlatformService {

    private static final String FAMILY_MEMBERS = "familyMembers";
    private static final String DATE_OF_BIRTH = "dateOfBirth";
    private static final String IS_DEPENDENT = "isDependent";
    private static final List<String> NUMBERS = List.of("age", "relationshipId", "maritalStatusId", "genderId", "professionId");
    private static final List<String> TEXTS = List.of("firstName", "middleName", "lastName", "qualification", "mobileNumber",
            "emailAddress", "address", DATE_OF_BIRTH, "locale", "dateFormat");
    /** Accepted, as before, but not used. */
    private static final List<String> IGNORED = List.of("id", "clientId", FAMILY_MEMBERS);

    private final PlatformSecurityContext context;
    private final CodeValueRepository codeValueRepository;
    private final ClientFamilyMembersRepository clientFamilyRepository;
    private final Validator validator;

    @Override
    public CommandProcessingResult addClientFamilyMember(final Client client, final JsonCommand command) {
        this.context.authenticatedUser();

        Long lastMemberId = null;
        for (final FamilyMemberCreateRequest request : readRequests(command.arrayOfParameterNamed(FAMILY_MEMBERS))) {
            final ClientFamilyMembers member = toFamilyMember(client, request);
            this.clientFamilyRepository.saveAndFlush(member);
            lastMemberId = member.getId();
        }
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(lastMemberId).build();
    }

    private List<FamilyMemberCreateRequest> readRequests(final JsonArray members) {
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder errorBuilder = new DataValidatorBuilder(errors).resource("client");
        final Set<ConstraintViolation<?>> violations = new LinkedHashSet<>();
        final List<FamilyMemberCreateRequest> requests = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) {
            final JsonElement element = members.get(i);
            if (!element.isJsonObject()) {
                errorBuilder.reset().parameter(FAMILY_MEMBERS).failWithCode("must.contain.objects", i);
                continue;
            }
            final JsonObject json = element.getAsJsonObject();
            refuseUnknownFields(json);
            final int errorsBefore = errors.size();
            checkTypes(json, i, errorBuilder);
            if (errors.size() == errorsBefore) {
                final FamilyMemberCreateRequest request = toRequest(json);
                violations.addAll(this.validator.validate(request));
                checkDateOfBirth(request, i, errorBuilder);
                requests.add(request);
            }
        }
        if (!errors.isEmpty()) {
            throw new PlatformApiDataValidationException(errors);
        }
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return requests;
    }

    private static void refuseUnknownFields(final JsonObject json) {
        final List<String> unknown = json.keySet().stream().filter(
                field -> !NUMBERS.contains(field) && !TEXTS.contains(field) && !IS_DEPENDENT.equals(field) && !IGNORED.contains(field))
                .toList();
        if (!unknown.isEmpty()) {
            throw new UnsupportedParameterException(unknown);
        }
    }

    private static void checkTypes(final JsonObject json, final int index, final DataValidatorBuilder errorBuilder) {
        for (final String field : TEXTS) {
            if (isNotSingleValue(json.get(field))) {
                errorBuilder.reset().parameter(field).failWithCode("must.be.a.single.value", index);
            }
        }
        for (final String field : NUMBERS) {
            if (isNotSingleValue(json.get(field)) || !isWholeNumberOrBlank(text(json, field))) {
                errorBuilder.reset().parameter(field).failWithCode("must.be.a.number", index);
            }
        }
        if (isNotSingleValue(json.get(IS_DEPENDENT)) || !isBooleanOrBlank(text(json, IS_DEPENDENT))) {
            errorBuilder.reset().parameter(IS_DEPENDENT).failWithCode("must.be.true.or.false", index);
        }
    }

    private static void checkDateOfBirth(final FamilyMemberCreateRequest request, final int index,
            final DataValidatorBuilder errorBuilder) {
        if (StringUtils.isBlank(request.getDateOfBirth())) {
            return;
        }
        final LocalDate dateOfBirth = dateOfBirth(request);
        if (dateOfBirth == null) {
            errorBuilder.reset().parameter(DATE_OF_BIRTH).value(request.getDateOfBirth()).failWithCode("invalid.date.format", index);
        } else if (DateUtils.isAfterBusinessDate(dateOfBirth)) {
            errorBuilder.reset().parameter(DATE_OF_BIRTH).value(dateOfBirth).failWithCode("must.not.be.in.the.future", index);
        }
    }

    private static boolean isNotSingleValue(final JsonElement value) {
        return value != null && !value.isJsonNull() && !value.isJsonPrimitive();
    }

    private static boolean isWholeNumberOrBlank(final String value) {
        if (StringUtils.isBlank(value)) {
            return true;
        }
        try {
            new BigDecimal(value.trim()).longValueExact();
            return true;
        } catch (final ArithmeticException | NumberFormatException e) {
            return false;
        }
    }

    private static boolean isBooleanOrBlank(final String value) {
        return StringUtils.isBlank(value) || "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value);
    }

    private static FamilyMemberCreateRequest toRequest(final JsonObject json) {
        return FamilyMemberCreateRequest.builder().firstName(text(json, "firstName")).middleName(text(json, "middleName"))
                .lastName(text(json, "lastName")).qualification(text(json, "qualification")).mobileNumber(text(json, "mobileNumber"))
                .emailAddress(text(json, "emailAddress")).address(text(json, "address")).age(number(json, "age"))
                .isDependent(Boolean.valueOf(text(json, IS_DEPENDENT))).relationshipId(number(json, "relationshipId"))
                .maritalStatusId(number(json, "maritalStatusId")).genderId(number(json, "genderId"))
                .professionId(number(json, "professionId")).dateOfBirth(text(json, DATE_OF_BIRTH)).locale(text(json, "locale"))
                .dateFormat(text(json, "dateFormat")).build();
    }

    /** The field as text; null if it is left out, null or not a single value. */
    private static String text(final JsonObject json, final String field) {
        final JsonElement value = json.get(field);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    private static Long number(final JsonObject json, final String field) {
        final String value = text(json, field);
        return StringUtils.isBlank(value) ? null : Long.valueOf(new BigDecimal(value.trim()).longValueExact());
    }

    private static LocalDate dateOfBirth(final FamilyMemberCreateRequest request) {
        return DateUtils.parseLocalDateOrNull(request.getDateOfBirth(), request.getDateFormat(), request.getLocale());
    }

    private ClientFamilyMembers toFamilyMember(final Client client, final FamilyMemberCreateRequest request) {
        return ClientFamilyMembers.fromJson(client, request.getFirstName(), StringUtils.defaultString(request.getMiddleName()),
                StringUtils.defaultString(request.getLastName()), StringUtils.defaultString(request.getQualification()),
                StringUtils.defaultString(request.getMobileNumber()), StringUtils.defaultIfBlank(request.getEmailAddress(), null),
                StringUtils.defaultIfBlank(request.getAddress(), null), request.getAge(), request.getIsDependent(),
                codeValue(request.getRelationshipId()), codeValue(request.getMaritalStatusId()), codeValue(request.getGenderId()),
                dateOfBirth(request), codeValue(request.getProfessionId()));
    }

    private CodeValue codeValue(final Long id) {
        return id == null ? null : this.codeValueRepository.getReferenceById(id);
    }
}
