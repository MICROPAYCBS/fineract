/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glenquiry.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountLedgerRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GlAccountLedgerDataValidatorTest {

    private GlAccountLedgerDataValidator validator;

    @BeforeEach
    void setUp() {
        validator = new GlAccountLedgerDataValidator();
    }

    @Test
    void acceptsValidRequest() {
        validator.validate(validBuilder().build());
    }

    @Test
    void acceptsDepartmentZero() {
        validator.validate(validBuilder().departmentId(0L).build());
    }

    @Test
    void rejectsMissingStartDate() {
        assertThatThrownBy(() -> validator.validate(validBuilder().startDate(null).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThatThrownBy(
                () -> validator.validate(validBuilder().startDate(LocalDate.of(2026, 7, 10)).endDate(LocalDate.of(2026, 7, 1)).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsBlankCurrency() {
        assertThatThrownBy(() -> validator.validate(validBuilder().currencyCode(" ").build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    private static GlAccountLedgerRequest.GlAccountLedgerRequestBuilder validBuilder() {
        return GlAccountLedgerRequest.builder() //
                .glAccountId(15L) //
                .startDate(LocalDate.of(2026, 7, 1)) //
                .endDate(LocalDate.of(2026, 7, 16)) //
                .officeId(1L) //
                .currencyCode("UGX");
    }
}
