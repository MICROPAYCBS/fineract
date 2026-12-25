/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ubo.service;

import static org.apache.fineract.fraud.FraudDatabase.MAKER;
import static org.apache.fineract.fraud.FraudDatabase.command;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Beneficial owners with their real SQL. */
class UboOnDatabaseTest {

    private final FraudDatabase db = new FraudDatabase();
    private final UboRepository repository = new UboRepository(db.jdbc());
    private UboWriteService underTest;
    private Long company;

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(MAKER);
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        underTest = new UboWriteService(context, new FromJsonHelper(), repository);
        company = db.client("Okello Ltd");
        db.set("m_client", company, "legal_form_enum", UboWriteService.LEGAL_FORM_ENTITY);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void anOwnerIsRecordedChangedAndDeactivated() {
        final Long passport = db.codeValue("Customer Identifier", "Passport");
        final Long uganda = db.codeValue("COUNTRY", "Uganda");
        final Long id = underTest.create(company,
                command("{\"uboName\": \" Jane Doe \", \"ownershipPercentage\": \"60,5\", \"locale\": \"de\", "
                        + "\"identificationTypeId\": " + passport + ", \"identificationNumber\": \"P1\", \"nationalityCountryId\": "
                        + uganda + ", \"pep\": true}"))
                .getResourceId();

        underTest.update(company, id, command("{\"ownershipPercentage\": 100}"));

        assertThat(repository.findById(id).orElseThrow()).satisfies(o -> {
            assertThat(o.uboName()).isEqualTo("Jane Doe");
            assertThat(o.ownershipPercentage()).isEqualByComparingTo("100");
            assertThat(o.identificationTypeId()).isEqualTo(passport);
            assertThat(o.identificationNumber()).isEqualTo("P1");
            assertThat(o.nationalityCountryId()).isEqualTo(uganda);
            assertThat(o.pep()).isTrue();
        });
        assertThatThrownBy(() -> underTest.create(company, command("{\"uboName\": \"B\", \"ownershipPercentage\": 1}")))
                .hasMessageContaining("101%");

        underTest.deactivate(company, id, command("{}"));
        assertThat(repository.totalActiveOwnership(company, null)).isEqualByComparingTo("0");
        assertThatThrownBy(() -> underTest.update(company, id, command("{\"pep\": false}"))).hasMessageContaining("inactive");
        assertThatThrownBy(() -> underTest.deactivate(company, id, command("{}"))).hasMessageContaining("already inactive");
    }

    @Test
    void whatIsSentHasToExistAndFit() {
        final Long gender = db.codeValue("Gender", "Female");
        assertThatThrownBy(() -> underTest.create(company,
                command("{\"uboName\": \"A\", \"ownershipPercentage\": 1.234, \"identificationTypeId\": " + gender
                        + ", \"nationalityCountryId\": " + gender + ", \"identificationNumber\": \"" + "9".repeat(300) + "\"}")))
                .isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                        e -> assertThat(e.getErrors()).extracting(error -> error.getParameterName()).containsExactlyInAnyOrder(
                                "ownershipPercentage", "identificationTypeId", "nationalityCountryId", "identificationNumber"));
        assertThatThrownBy(() -> underTest.validate(" ", null)).isInstanceOf(InvalidJsonException.class);
        assertThatThrownBy(() -> underTest.create(9999L, command("{}"))).isInstanceOf(ClientNotFoundException.class);
        final Long id = underTest.create(company, command("{\"uboName\": \"A\", \"ownershipPercentage\": 1}")).getResourceId();
        assertThatThrownBy(() -> underTest.update(db.client("Other"), id, command("{}"))).hasMessageContaining("does not exist");
    }
}
