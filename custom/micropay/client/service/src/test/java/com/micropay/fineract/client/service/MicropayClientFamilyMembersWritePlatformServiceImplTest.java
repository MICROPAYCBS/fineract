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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembers;
import org.apache.fineract.portfolio.client.domain.ClientFamilyMembersRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Family members sent with a new client. Each member must be saved with its own details only: a detail that is left out
 * stays empty, whatever the member before it had.
 */
@ExtendWith(MockitoExtension.class)
class MicropayClientFamilyMembersWritePlatformServiceImplTest {

    private static final String FULL_MEMBER = "{\"firstName\":\"Amina\",\"middleName\":\"Grace\",\"lastName\":\"Okello\","
            + "\"qualification\":\"Diploma\",\"mobileNumber\":\"0772000001\",\"emailAddress\":\"amina@example.org\","
            + "\"address\":\"Plot 1\",\"age\":36,\"isDependent\":true,\"relationshipId\":1,\"maritalStatusId\":2,\"genderId\":3,"
            + "\"professionId\":4,\"dateOfBirth\":\"17 May 1990\",\"dateFormat\":\"dd MMMM yyyy\",\"locale\":\"en\"}";

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CodeValueRepository codeValues;
    @Mock
    private ClientFamilyMembersRepository repository;
    @Mock
    private Client client;

    private final FromJsonHelper jsonHelper = new FromJsonHelper();
    private final Map<Long, CodeValue> codes = new HashMap<>();
    private final List<ClientFamilyMembers> saved = new ArrayList<>();
    private MicropayClientFamilyMembersWritePlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 23))));
        this.service = new MicropayClientFamilyMembersWritePlatformServiceImpl(this.context, this.codeValues, this.repository,
                VALIDATORS.getValidator());
        lenient().when(this.codeValues.getReferenceById(anyLong()))
                .thenAnswer(call -> this.codes.computeIfAbsent(call.getArgument(0), id -> mock(CodeValue.class)));
        lenient().when(this.repository.saveAndFlush(any(ClientFamilyMembers.class))).thenAnswer(call -> {
            final ClientFamilyMembers member = call.getArgument(0);
            this.saved.add(member);
            ReflectionTestUtils.setField(member, "id", 500L + this.saved.size());
            return member;
        });
    }

    @AfterAll
    static void closeValidators() {
        VALIDATORS.close();
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private CommandProcessingResult add(final String... members) {
        final String json = "{\"familyMembers\":[" + String.join(",", members) + "]}";
        return this.service.addClientFamilyMember(this.client, JsonCommand.fromExistingCommand(900L, json, this.jsonHelper.parse(json),
                this.jsonHelper, "CLIENT", null, null, null, null, null, null, null, null));
    }

    @Test
    void aMemberIsSavedWithAllItsDetails() {
        final CommandProcessingResult result = add(FULL_MEMBER);

        assertThat(this.saved).hasSize(1);
        final ClientFamilyMembers member = this.saved.get(0);
        assertThat(member.getClient()).isSameAs(this.client);
        assertThat(member.getFirstName()).isEqualTo("Amina");
        assertThat(member.getMiddleName()).isEqualTo("Grace");
        assertThat(member.getLastName()).isEqualTo("Okello");
        assertThat(member.getQualification()).isEqualTo("Diploma");
        assertThat(member.getMobileNumber()).isEqualTo("0772000001");
        assertThat(member.getEmailAddress()).isEqualTo("amina@example.org");
        assertThat(member.getAddress()).isEqualTo("Plot 1");
        assertThat(member.getAge()).isEqualTo(36L);
        assertThat(member.getIsDependent()).isTrue();
        assertThat(member.getRelationship()).isSameAs(this.codes.get(1L));
        assertThat(member.getMaritalStatus()).isSameAs(this.codes.get(2L));
        assertThat(member.getGender()).isSameAs(this.codes.get(3L));
        assertThat(member.getProfession()).isSameAs(this.codes.get(4L));
        assertThat(member.getDateOfBirth()).isEqualTo(LocalDate.of(1990, 5, 17));
        assertThat(result.getResourceId()).isEqualTo(501L);
        assertThat(result.getCommandId()).isEqualTo(900L);
    }

    @Test
    void aMemberDoesNotTakeDetailsFromTheOneBefore() {
        add(FULL_MEMBER, "{\"firstName\":\"Musa\",\"relationshipId\":5}");

        assertThat(this.saved).hasSize(2);
        assertThat(this.saved.get(1).getFirstName()).isEqualTo("Musa");
        assertThat(this.saved.get(1).getRelationship()).isSameAs(this.codes.get(5L));
        assertOnlyNameAndRelationship(this.saved.get(1));
    }

    @Test
    void detailsSentAsNullAreLeftEmpty() {
        add("{\"firstName\":\"Musa\",\"middleName\":null,\"lastName\":null,\"qualification\":null,\"mobileNumber\":null,"
                + "\"emailAddress\":null,\"address\":null,\"age\":null,\"isDependent\":null,\"relationshipId\":5,"
                + "\"maritalStatusId\":null,\"genderId\":null,\"professionId\":null,\"dateOfBirth\":null}");

        assertThat(this.saved).hasSize(1);
        assertOnlyNameAndRelationship(this.saved.get(0));
    }

    private static void assertOnlyNameAndRelationship(final ClientFamilyMembers member) {
        assertThat(member.getMiddleName()).isEmpty();
        assertThat(member.getLastName()).isEmpty();
        assertThat(member.getQualification()).isEmpty();
        assertThat(member.getMobileNumber()).isEmpty();
        assertThat(member.getEmailAddress()).isNull();
        assertThat(member.getAddress()).isNull();
        assertThat(member.getAge()).isNull();
        assertThat(member.getIsDependent()).isFalse();
        assertThat(member.getMaritalStatus()).isNull();
        assertThat(member.getGender()).isNull();
        assertThat(member.getProfession()).isNull();
        assertThat(member.getDateOfBirth()).isNull();
    }

    @Test
    void blankContactDetailsAreStoredAsNone() {
        add("{\"firstName\":\"Musa\",\"relationshipId\":5,\"emailAddress\":\" \",\"address\":\"\"}");

        assertThat(this.saved.get(0).getEmailAddress()).isNull();
        assertThat(this.saved.get(0).getAddress()).isNull();
    }

    @Test
    void theResultNamesTheLastMemberSaved() {
        assertThat(add(FULL_MEMBER, FULL_MEMBER).getResourceId()).isEqualTo(502L);
    }

    @Test
    void anEmptyListSavesNothing() {
        assertThat(add().getResourceId()).isNull();
        assertThat(this.saved).isEmpty();
    }

    @Test
    void unknownDetailsAndUnreadableDatesAreRefused() {
        assertThrows(UnsupportedParameterException.class, () -> add("{\"firstName\":\"Musa\",\"relationshipId\":5,\"nickname\":\"M\"}"));
        assertThrows(PlatformApiDataValidationException.class, () -> add("{\"firstName\":\"Musa\",\"relationshipId\":5,"
                + "\"dateOfBirth\":\"1990-05-17\",\"dateFormat\":\"dd MMMM yyyy\",\"locale\":\"en\"}"));

        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void theEndpointsRulesApply() {
        assertThrows(ConstraintViolationException.class, () -> add("{\"relationshipId\":5}"));
        assertThrows(ConstraintViolationException.class, () -> add("{\"firstName\":\" \",\"relationshipId\":5}"));
        assertThrows(ConstraintViolationException.class, () -> add("{\"firstName\":\"Musa\"}"));
        assertThrows(ConstraintViolationException.class, () -> add("{\"firstName\":\"Musa\",\"relationshipId\":0}"));
        assertThrows(ConstraintViolationException.class, () -> add(musaWith("age", "-1")));
        assertThrows(ConstraintViolationException.class, () -> add(musaWith("genderId", "0")));
        assertThrows(ConstraintViolationException.class, () -> add(musaWith("lastName", "\"" + "x".repeat(101) + "\"")));
        assertThrows(ConstraintViolationException.class, () -> add(musaWith("emailAddress", "\"" + "x".repeat(51) + "\"")));

        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void oneWrongMemberStopsAllOfThem() {
        assertThrows(ConstraintViolationException.class, () -> add(FULL_MEMBER, "{\"firstName\":\"Musa\"}"));

        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void valuesOfTheWrongKindAreNamed() {
        assertRefused("familyMembers", "\"Musa\"");
        assertRefused("firstName", "{\"firstName\":{},\"relationshipId\":5}");
        assertRefused("age", musaWith("age", "\"old\""));
        assertRefused("age", musaWith("age", "1.5"));
        assertRefused("genderId", musaWith("genderId", "[3]"));
        assertRefused("isDependent", musaWith("isDependent", "\"maybe\""));

        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void aDateOfBirthInTheFutureIsRefused() {
        final String format = "\",\"dateFormat\":\"yyyy-MM-dd\",\"locale\":\"en";
        assertRefused("dateOfBirth", musaWith("dateOfBirth", "\"2026-12-24" + format + "\""));

        add(musaWith("dateOfBirth", "\"2026-12-23" + format + "\""));
        assertThat(this.saved.get(0).getDateOfBirth()).isEqualTo(LocalDate.of(2026, 12, 23));
    }

    @Test
    void anInfantAndBlankOptionalDetailsAreAccepted() {
        add("{\"firstName\":\"Musa\",\"relationshipId\":\"5\",\"age\":0,\"middleName\":\"\",\"mobileNumber\":\"\",\"genderId\":\"\",\"dateOfBirth\":\"\"}");

        assertThat(this.saved.get(0).getAge()).isZero();
        assertThat(this.saved.get(0).getMiddleName()).isEmpty();
        assertThat(this.saved.get(0).getGender()).isNull();
        assertThat(this.saved.get(0).getDateOfBirth()).isNull();
    }

    private static String musaWith(final String field, final String value) {
        return "{\"firstName\":\"Musa\",\"relationshipId\":5,\"" + field + "\":" + value + "}";
    }

    private void assertRefused(final String field, final String member) {
        final PlatformApiDataValidationException refused = assertThrows(PlatformApiDataValidationException.class, () -> add(member));
        assertThat(refused.getErrors()).extracting(ApiParameterError::getParameterName).containsExactly(field);
    }
}
